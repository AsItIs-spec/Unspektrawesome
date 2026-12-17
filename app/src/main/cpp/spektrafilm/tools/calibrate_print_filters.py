#!/usr/bin/env python3
"""Calibrate filtered-enlarger neutral filtration for the added negative stocks.

Run with the same numpy/scipy/colour-science environment as generate_profile_curves.py:
  python calibrate_print_filters.py --write
  python calibrate_print_filters.py --check

Matches the renderer's fine 5 nm uniform-patch spectral equations with Arctic
neutral normalization (18.4% gray -> film log exposure zero), normalized film
curves, geometric-mean print exposure, paper development and CAT02/sRGB scanning.
Fit only magenta/yellow filtration with cyan fixed at zero, like existing data.
No global tint, film curve, exposure default or direct-scan processing is changed.
This reference excludes grain, DIR, spatial effects, scanner edits and reduced
spectral/preview LUT approximations; it is not a substitute for device validation.
"""
import argparse
import json

import colour
import numpy as np
from scipy.optimize import least_squares

import generate_profile_curves as generator

STOCKS = (
    "fujifilm_classic_neg", "fujifilm_eterna_250", "fujifilm_eterna_250d",
    "fujifilm_eterna_400", "fujifilm_eterna_500",
)
FILTER_PATH = generator.DATA_DIR / "filters/neutral_print_filters.json"


class NeutralPrintReference:
    def __init__(self):
        self.profiles = {
            stock: generator._load_profile(stock)
            for stock in (*STOCKS, *generator.PAPERS, "fujifilm_xtra_400", "kodak_portra_400")
        }
        self.cmfs = np.asarray(generator.STANDARD_OBSERVER_CMFS[:], dtype=float)
        self.filters = np.clip(generator.custom_dichroic_filters.filters, 0, 1)
        self.lamp = np.asarray(generator.standard_illuminant("TH-KG3"))
        self.scan_matrices = {}
        for stock, profile in self.profiles.items():
            light = np.asarray(generator.standard_illuminant(profile["info"]["viewing_illuminant"]))
            white = colour.XYZ_to_xy(light @ self.cmfs)
            # Columns implement the same CAT02 XYZ -> linear sRGB transform as the generator.
            matrix = np.stack([
                colour.XYZ_to_RGB(xyz, colourspace="sRGB", illuminant=white,
                                  chromatic_adaptation_transform="CAT02", apply_cctf_encoding=False)
                for xyz in np.eye(3)
            ], axis=1)
            self.scan_matrices[stock] = (light, matrix)

    def density(self, stock, log_exposure, film=False):
        data = self.profiles[stock]["data"]
        curves = np.asarray(data["density_curves"], dtype=float)
        if film:
            curves = curves - np.min(curves, axis=0)
        return np.array([np.interp(log_exposure[channel], data["log_exposure"], curves[:, channel])
                         for channel in range(3)])

    def transmission(self, stock, density):
        data = self.profiles[stock]["data"]
        dyes = np.asarray(data["channel_density"], dtype=float)
        base = np.asarray(data["base_density"], dtype=float)
        # Match makePackedSpectralDensity: missing measurements contribute zero light.
        valid = np.isfinite(dyes).all(axis=1) & np.isfinite(base)
        result = np.zeros(len(base))
        result[valid] = 10 ** (-(dyes[valid] @ density + base[valid]))
        return result

    def print_raw(self, film, paper, cc, ev=0):
        density = self.density(film, [ev * np.log10(2)] * 3, film=True)
        wheel = 10 ** (-np.maximum(cc, 0) / 100)
        light = self.lamp * np.prod(1 - (1 - self.filters) * (1 - wheel), axis=1)
        sensitivity = np.asarray(self.profiles[paper]["data"]["log_sensitivity"], dtype=float)
        sensitivity = np.nan_to_num(10 ** sensitivity, nan=0, posinf=0, neginf=0)
        return (self.transmission(film, density) * light) @ sensitivity

    def render(self, film, paper, cc, ev=0):
        midgray = np.maximum(self.print_raw(film, paper, cc), 1e-10)
        gain = 1 / np.exp(np.mean(np.log(midgray)))
        raw = self.print_raw(film, paper, cc, ev) * gain
        density = self.density(paper, np.log10(raw + 1e-10))
        light, matrix = self.scan_matrices[paper]
        xyz = (self.transmission(paper, density) * light) @ self.cmfs / (light @ self.cmfs[:, 1])
        return matrix @ xyz

    def fit(self, film, paper):
        def residual(my):
            rgb = self.render(film, paper, [0, *my])
            return np.array([rgb[0] - rgb[1], rgb[2] - rgb[1]])
        result = least_squares(residual, [65, 55], bounds=([0, 0], [200, 200]),
                               xtol=1e-12, ftol=1e-12, gtol=1e-12, max_nfev=200)
        if not result.success or np.linalg.norm(result.fun) > 1e-7:
            raise ValueError(f"Neutral calibration did not converge: {film} / {paper}")
        return [0.0, *[round(float(value), 6) for value in result.x]]

    def check(self, table):
        worst = 0.0
        for paper in generator.PAPERS:
            for film in STOCKS:
                cc = table.get(paper, {}).get("TH-KG3", {}).get(film)
                if cc is None or np.shape(cc) != (3,) or not np.isfinite(cc).all() or np.any(np.asarray(cc) < 0):
                    raise ValueError(f"Missing or invalid neutral filters: {film} / {paper}")
                rgb = self.render(film, paper, cc)
                if not np.isfinite(rgb).all() or np.min(rgb) <= 0.01:
                    raise ValueError(f"Invalid or black neutral result: {film} / {paper}: {rgb}")
                imbalance = float(np.max(rgb) / np.min(rgb) - 1)
                worst = max(worst, imbalance)
                if imbalance > 1e-5:
                    raise ValueError(f"Neutral balance drift: {film} / {paper}: {rgb}")
                for ev in (-3, -2, -1, 0, 1, 2, 3):
                    if not np.isfinite(self.render(film, paper, cc, ev)).all():
                        raise ValueError(f"Non-finite gray ramp: {film} / {paper}")
        return worst


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--write", action="store_true")
    action.add_argument("--check", action="store_true")
    args = parser.parse_args()
    reference = NeutralPrintReference()
    table = json.loads(FILTER_PATH.read_text(encoding="utf-8"))
    if args.write:
        for paper in generator.PAPERS:
            for film in STOCKS:
                table.setdefault(paper, {}).setdefault("TH-KG3", {})[film] = reference.fit(film, paper)
        reference.check(table)
        FILTER_PATH.write_text(json.dumps(table, indent=4, ensure_ascii=False, allow_nan=False) + "\n", encoding="utf-8")
    worst = reference.check(table)
    print(f"Verified {len(STOCKS) * len(generator.PAPERS)} film/paper calibrations; "
          f"worst linear-RGB neutral imbalance: {worst:.3g}")


if __name__ == "__main__":
    main()
