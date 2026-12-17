#!/usr/bin/env python3
"""Prepare supplied spectral stock JSONs without changing the Android stock ordering.

Requires numpy and scipy (also required by generate_profile_curves.py).
Existing bundled profiles are never overwritten with different content.
"""
import argparse
import copy
import json
from pathlib import Path

import numpy as np
from scipy.optimize import nnls

PROFILE_DIR = Path(__file__).resolve().parents[1] / "Resources/data/profiles"
VARIANTS = {
    "fujifilm_astia_soft": "fujifilm_provia_100f",
    "fujifilm_classic_chrome": "fujifilm_provia_100f",
    "fujifilm_classic_neg": "fujifilm_xtra_400",
    "fujifilm_velvia_vivid": "fujifilm_velvia_100",
}


def validate(profile):
    data = profile["data"]
    shapes = {"wavelengths": (81,), "log_sensitivity": (81, 3),
              "channel_density": (81, 3), "base_density": (81,),
              "log_exposure": (256,), "density_curves": (256, 3),
              "density_curves_layers": (256, 3, 3)}
    for key, shape in shapes.items():
        values = np.asarray(data[key], dtype=float)
        if values.shape != shape or np.isinf(values).any():
            raise ValueError(f"Invalid {key} shape or infinite values")
        # Null spectral entries represent unmeasured wavelengths, as in bundled stocks.
        if key not in {"log_sensitivity", "channel_density", "base_density"} and not np.isfinite(values).all():
            raise ValueError(f"Non-finite {key}")
    if not np.array_equal(data["wavelengths"], np.arange(380, 781, 5)):
        raise ValueError("Expected the renderer's 380..780 nm / 5 nm spectral grid")
    if not np.all(np.diff(data["log_exposure"]) > 0):
        raise ValueError("Exposure samples must be strictly increasing")
    if len(data.get("hanatos2025_adaptation_window_params", [])) != 4:
        raise ValueError("Expected four adaptation window parameters")


def prepare(source, allow_estimates=False):
    validate(source)
    profile = copy.deepcopy(source)
    stock = profile["info"]["stock"]
    data = profile["data"]
    exposure = np.asarray(data["log_exposure"], dtype=float)
    curves = np.asarray(data["density_curves"], dtype=float)
    details = {"version": 1, "measured_calibration": False}
    if stock in VARIANTS:
        parent = VARIANTS[stock]
        original = json.loads((PROFILE_DIR / f"{parent}.json").read_text())
        archive = json.loads((PROFILE_DIR / "archive" / f"{parent}.json").read_text())
        for key in data:
            if key != "density_curves" and data[key] != original["data"].get(key):
                raise ValueError(f"{stock}: unexpected change to parent {key}")
        parent_curves = np.asarray(original["data"]["density_curves"], dtype=float)
        parent_exposure = np.asarray(original["data"]["log_exposure"], dtype=float)
        parent_neutral = archive["info"]["fitted_cmy_midscale_neutral_density"]
        anchors = []
        neutral = []
        for channel in range(3):
            order = np.argsort(parent_curves[:, channel])
            anchor = float(np.interp(parent_neutral[channel], parent_curves[order, channel], parent_exposure[order]))
            anchors.append(anchor)
            neutral.append(float(np.interp(anchor, exposure, curves[:, channel])))
        details.update(method="parent-neutral-exposure-mapped-through-modified-curves",
                       reference_stock=parent, log_exposure_anchors=anchors,
                       layer_curve_note="Original parent layer curves retained as supplied; the modified total curves are an artistic approximation, not a refitted emulsion model.")
    elif "midscale_neutral_density" in data:
        # Fit spectral density = base density + CMY dye densities @ channel amounts.
        dyes = np.asarray(data["channel_density"], dtype=float)
        base = np.asarray(data["base_density"], dtype=float)
        target = np.asarray(data["midscale_neutral_density"], dtype=float)
        if target.shape != base.shape:
            raise ValueError("Invalid midscale spectral density shape")
        valid = np.isfinite(target) & np.isfinite(base) & np.isfinite(dyes).all(axis=1)
        matrix = dyes[valid]
        if len(matrix) < 3 or np.linalg.matrix_rank(matrix) < 3:
            raise ValueError("Not enough independent spectral measurements to fit CMY")
        fitted, residual = nnls(matrix, (target - base)[valid])
        neutral = fitted.tolist()
        details.update(method="nonnegative-least-squares-spectral-midscale-fit",
                       spectral_samples=int(valid.sum()), residual_l2=float(residual))
    else:
        if not allow_estimates:
            raise ValueError(f"{stock}: no neutral target; pass --allow-estimates for a documented log-exposure-zero estimate")
        if not exposure[0] <= 0 <= exposure[-1]:
            raise ValueError("Cannot estimate neutral outside the sampled exposure range")
        neutral = [float(np.interp(0, exposure, curves[:, channel])) for channel in range(3)]
        details.update(method="estimated-density-at-relative-log-exposure-zero", approximate=True,
                       warning="No measured neutral target was supplied. This is an unvalidated APD calibration estimate, not a measured or spectrally fitted neutral. Requires visual/color validation.")
    if len(neutral) != 3 or not np.isfinite(neutral).all():
        raise ValueError("Invalid derived neutral")
    profile["info"]["fitted_cmy_midscale_neutral_density"] = neutral
    # Preserve provenance/license and explicitly separate derived values from source data.
    profile["metadata"]["unspektrawesome_compatibility"] = details
    return profile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input_directory", type=Path)
    parser.add_argument("--output-directory", type=Path, default=PROFILE_DIR)
    parser.add_argument("--allow-estimates", action="store_true")
    args = parser.parse_args()
    pending = []
    for path in sorted(args.input_directory.glob("*.json")):
        source = json.loads(path.read_text())
        stock = source["info"]["stock"]
        if stock != path.stem:
            raise ValueError(f"Stock identity does not match filename: {path.name}")
        bundled = PROFILE_DIR / path.name
        if bundled.exists() and json.loads(bundled.read_text()) == source:
            validate(source)
            print(f"Unchanged bundled stock: {stock}")
            continue
        if bundled.exists() and "unspektrawesome_compatibility" not in json.loads(bundled.read_text()).get("metadata", {}):
            raise ValueError(f"Refusing to replace existing stock: {stock}")
        destination = args.output_directory / path.name
        prepared = prepare(source, args.allow_estimates)
        if destination.exists() and json.loads(destination.read_text()) != prepared:
            raise ValueError(f"Refusing to overwrite different prepared stock: {stock}")
        pending.append((destination, prepared))
    for destination, profile in pending:
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_text(json.dumps(profile, indent=2, allow_nan=False) + "\n")
        print(f"Prepared {destination.name}: {profile['metadata']['unspektrawesome_compatibility']['method']}")


if __name__ == "__main__":
    main()
