"""Run with: python -m unittest discover -s app/src/main/cpp/spektrafilm/tools -p 'test_*.py'"""
import copy
import json
import unittest

import numpy as np

import prepare_android_profiles as prepare


class ProfilePreparationTests(unittest.TestCase):
    def load(self, stock):
        return json.loads((prepare.PROFILE_DIR / f"{stock}.json").read_text())

    def test_fit_matches_existing_reversal_archive_calibration(self):
        for stock in ("fujifilm_provia_100f", "fujifilm_velvia_100"):
            with self.subTest(stock=stock):
                profile = self.load(stock)
                result = prepare.prepare(profile)
                archive = json.loads((prepare.PROFILE_DIR / "archive" / f"{stock}.json").read_text())
                np.testing.assert_allclose(result["info"]["fitted_cmy_midscale_neutral_density"],
                                           archive["info"]["fitted_cmy_midscale_neutral_density"], atol=1e-8, rtol=0)
                self.assertEqual(result["data"], profile["data"])

    def test_all_prepared_profiles_reproduce_and_preserve_data(self):
        for path in prepare.PROFILE_DIR.glob("*.json"):
            profile = json.loads(path.read_text())
            if "unspektrawesome_compatibility" not in profile["metadata"]:
                continue
            with self.subTest(stock=path.stem):
                source = copy.deepcopy(profile)
                del source["metadata"]["unspektrawesome_compatibility"]
                del source["info"]["fitted_cmy_midscale_neutral_density"]
                snapshot = copy.deepcopy(source)
                result = prepare.prepare(source, allow_estimates=True)
                self.assertEqual(source, snapshot)
                self.assertEqual(result, profile)
                self.assertEqual(result["data"], source["data"])
                for key, value in source["metadata"].items():
                    self.assertEqual(result["metadata"][key], value)

    def test_estimates_require_explicit_opt_in(self):
        source = self.load("fujifilm_astia_100f")
        with self.assertRaisesRegex(ValueError, "allow-estimates"):
            prepare.prepare(source)
        result = prepare.prepare(source, allow_estimates=True)
        self.assertTrue(result["metadata"]["unspektrawesome_compatibility"]["approximate"])

    def test_invalid_shapes_and_exposure_rejected(self):
        source = self.load("fujifilm_astia_100f")
        bad = copy.deepcopy(source)
        bad["data"]["density_curves"][0].pop()
        with self.assertRaises(ValueError):
            prepare.validate(bad)
        bad = copy.deepcopy(source)
        bad["data"]["log_exposure"][1] = bad["data"]["log_exposure"][0]
        with self.assertRaises(ValueError):
            prepare.validate(bad)

    def test_unexpected_variant_changes_rejected(self):
        source = self.load("fujifilm_classic_chrome")
        source["data"]["log_sensitivity"][0][0] += 0.1
        with self.assertRaisesRegex(ValueError, "unexpected change"):
            prepare.prepare(source)


if __name__ == "__main__":
    unittest.main()
