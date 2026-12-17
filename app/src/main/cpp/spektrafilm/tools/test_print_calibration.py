"""Uniform-patch spectral regressions, not Android/GPU image equivalence tests."""
import copy
import unittest
from unittest.mock import patch

import numpy as np

import calibrate_print_filters as calibration
import generate_profile_curves as generator


class PrintCalibrationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.reference = calibration.NeutralPrintReference()
        cls.table = generator.read_neutral_print_filters()

    def test_all_40_pairs_have_neutral_midgray_and_finite_ramps(self):
        self.assertLess(self.reference.check(self.table), 1e-5)

    def test_calibration_is_reproducible(self):
        for paper in generator.PAPERS:
            for film in calibration.STOCKS:
                with self.subTest(film=film, paper=paper):
                    np.testing.assert_allclose(
                        self.reference.fit(film, paper), self.table[paper]["TH-KG3"][film],
                        atol=2e-5, rtol=0,
                    )

    def test_generic_fallback_reproduces_large_cast_and_calibration_removes_it(self):
        paper = "kodak_supra_endura"
        for film in calibration.STOCKS:
            with self.subTest(film=film):
                before = self.reference.render(film, paper, [0, 65, 55])
                after = self.reference.render(film, paper, self.table[paper]["TH-KG3"][film])
                self.assertGreater(float(np.max(before) / np.min(before)), 2)
                self.assertLess(float(np.max(after) / np.min(after)), 1.00001)
                # No exposure-default change or black/white clipping is hiding the cast.
                self.assertTrue(np.all((after > .1) & (after < .3)))

    def test_existing_reference_stocks_are_still_neutral(self):
        for film in ("fujifilm_xtra_400", "kodak_portra_400"):
            rgb = self.reference.render(film, "kodak_supra_endura",
                                        self.table["kodak_supra_endura"]["TH-KG3"][film])
            self.assertLess(float(np.max(rgb) / np.min(rgb)), 1.02)

    def test_missing_negative_calibration_fails_generation_instead_of_using_fallback(self):
        table = copy.deepcopy(self.table)
        del table["kodak_supra_endura"]["TH-KG3"]["fujifilm_classic_neg"]
        with patch.object(generator, "read_neutral_print_filters", return_value=table):
            with self.assertRaisesRegex(ValueError, "Missing neutral print filters.*fujifilm_classic_neg"):
                generator._neutral_print_filter_table()

    def test_invalid_filter_values_fail_generation(self):
        for value in ([0, -1, 55], [0, float("nan"), 55], [0, 65]):
            table = copy.deepcopy(self.table)
            table["kodak_supra_endura"]["TH-KG3"]["fujifilm_classic_neg"] = value
            with patch.object(generator, "read_neutral_print_filters", return_value=table):
                with self.assertRaisesRegex(ValueError, "Invalid neutral print filters"):
                    generator._neutral_print_filter_table()

    def test_generated_table_contains_calibration_at_correct_offsets(self):
        generated = generator._neutral_print_filter_table()
        for paper_index, paper in enumerate(generator.PAPERS):
            for film in calibration.STOCKS:
                index = paper_index * len(generator.FILMS) + generator.FILMS.index(film)
                self.assertEqual(generated[index], self.table[paper]["TH-KG3"][film])


if __name__ == "__main__":
    unittest.main()
