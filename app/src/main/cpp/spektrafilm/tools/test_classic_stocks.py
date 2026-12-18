"""Two-stock integration checks. Run with python -m unittest discover -s this directory."""
import json
from pathlib import Path
import re
import unittest

from ofx_stock_lists import FILMS, PAPERS, _LEGACY_FILM_ORDER

MAIN = Path(__file__).resolve().parents[3]
JAVA = MAIN / "java/com/unspektrawesome"
DATA = MAIN / "cpp/spektrafilm/Resources/data"


class ClassicStockTests(unittest.TestCase):
    def test_only_two_additions_and_stable_original_ids(self):
        self.assertEqual(FILMS, list(_LEGACY_FILM_ORDER) + [
            "kodak_trix", "fujifilm_classic_chrome", "fujifilm_classic_neg"])
        source = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        labels = re.search(r"val FILM_LABELS = listOf\((.*?)\n        \)", source, re.S)[1]
        labels = re.findall(r'"([^"]+)"', labels)
        self.assertEqual(len(labels), 23)
        for i in (21, 22):
            profile = json.loads((DATA / "profiles" / f"{FILMS[i]}.json").read_text())
            self.assertEqual(profile["info"]["stock"], FILMS[i])
            self.assertEqual(labels[i], profile["info"]["name"])
            self.assertEqual(len(profile["info"]["fitted_cmy_midscale_neutral_density"]), 3)
            self.assertFalse(profile["metadata"]["unspektrawesome_compatibility"]["measured_calibration"])
        header = (MAIN / "cpp/spektrafilm/src/SpektraProfileCurves.h").read_text()
        self.assertIn("kSpektraFilmCount = 23u", header)

    def test_both_selectors_and_output_defaults(self):
        selector = (JAVA / "ui/camera/SpektraLookSelector.kt").read_text()
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        # Neither addition is filtered from the card selector.
        hidden = selector.split("private val filmCards =", 1)[1].split("private val filmCardLabels", 1)[0]
        self.assertNotIn("Classic", hidden)
        self.assertIn("SpektraLook.stock(p, filmCards[it].index)", selector)
        self.assertIn("SpektraLook.stock(p, it)", tray)
        look = (JAVA / "spektra/SpektraLook.kt").read_text()
        self.assertIn("21 -> params.copy(film = index, process = 1, scanNegativeInvert = false)", look)
        self.assertIn("22 -> params.copy(film = index, process = 0, scanNegativeInvert = false)", look)
        self.assertIn("else -> params.copy(film = index)", look)
        self.assertIn("update(p.copy(process = it))", tray)

    def test_classic_neg_has_all_paper_calibrations(self):
        filters = json.loads((DATA / "filters/neutral_print_filters.json").read_text())
        for paper in PAPERS:
            values = filters[paper]["TH-KG3"]["fujifilm_classic_neg"]
            self.assertEqual(len(values), 3)
            self.assertEqual(values[0], 0)
            self.assertTrue(all(0 <= x <= 200 for x in values))


if __name__ == "__main__":
    unittest.main()
