"""Cross-language stock catalog regression checks; no Android SDK required."""
import importlib.util
import json
from pathlib import Path
import re
import unittest

from ofx_stock_lists import (
    DEFAULT_FILM_INDEX, DEFAULT_PAPER_INDEX, FILMS, PAPERS, _LEGACY_FILM_ORDER,
)

MAIN = Path(__file__).resolve().parents[3]
JAVA = MAIN / "java/com/unspektrawesome"
PROFILES = MAIN / "cpp/spektrafilm/Resources/data/profiles"


class StockCatalogTests(unittest.TestCase):
    def test_saved_stock_indices_are_preserved(self):
        self.assertEqual(FILMS[:20], list(_LEGACY_FILM_ORDER))
        self.assertEqual(FILMS[20], "kodak_trix")
        self.assertEqual(DEFAULT_FILM_INDEX, 2)
        self.assertEqual(DEFAULT_PAPER_INDEX, 4)
        self.assertEqual(len(FILMS), 32)
        self.assertEqual(len(set(FILMS)), len(FILMS))

    def test_android_labels_match_native_order(self):
        source = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        labels = re.search(r"val FILM_LABELS = listOf\((.*?)\n        \)", source, re.S)[1]
        labels = re.findall(r'"([^"]+)"', labels)
        self.assertEqual(len(labels), len(FILMS))
        # Existing labels intentionally differ in capitalization / Tri-X's marketing name.
        for index in range(21, len(FILMS)):
            profile = json.loads((PROFILES / f"{FILMS[index]}.json").read_text())
            self.assertEqual(labels[index], profile["info"]["name"])
        self.assertIn("const val TRI_X_INDEX = 20", source)

    def test_every_native_stock_has_matching_profile(self):
        for stock in FILMS + PAPERS:
            with self.subTest(stock=stock):
                profile = json.loads((PROFILES / f"{stock}.json").read_text())
                self.assertEqual(profile["info"]["stock"], stock)

    def test_main_selector_does_not_hide_compiled_stocks(self):
        source = (JAVA / "ui/camera/SpektraLookSelector.kt").read_text()
        self.assertIn("private val filmCards = SpektraFilmParams.FILM_LABELS.withIndex().toList()", source)
        self.assertIn("SpektraLook.stock(p, filmCards[it].index)", source)
        self.assertIn("cardIds = filmCards.map { it.index.toString() }", source)
        self.assertIn("SpektraLook.stockKind(filmCards[index].index)", source)
        self.assertNotIn('if (index >= 16) "Color reversal"', source)

    def test_classifications_match_profile_types(self):
        # Parse the simple Kotlin when ranges so native metadata and UI categories cannot drift.
        source = (JAVA / "spektra/SpektraLook.kt").read_text()
        branches = re.findall(r'((?:in \d+\.\.\d+(?:, )?)+) -> "([^"]+)"', source)
        categories = {}
        for ranges, category in branches:
            for low, high in re.findall(r"in (\d+)\.\.(\d+)", ranges):
                for index in range(int(low), int(high) + 1):
                    categories[index] = category
        for index, stock in enumerate(FILMS):
            profile = json.loads((PROFILES / f"{stock}.json").read_text())
            if index == 20:
                continue
            info = profile["info"]
            expected = "Color reversal" if info["type"] == "positive" else (
                "Motion picture negative" if info["use"] == "cine" else "Color negative")
            self.assertEqual(categories.get(index, "Color negative"), expected, stock)

    def test_stock_output_policy_matches_requested_list(self):
        source = (JAVA / "spektra/SpektraLook.kt").read_text()
        indices = re.search(r"private val scanNegativeStocks = setOf\(([^)]+)\)", source)[1]
        indices = {int(value.strip()) for value in indices.split(",")}
        expected = {
            "kodak_ektachrome_100", "kodak_kodachrome_64", "fujifilm_velvia_100",
            "fujifilm_provia_100f", "fujifilm_astia_100f", "fujifilm_astia_soft",
            "fujifilm_classic_chrome", "fujifilm_velvia_100f", "fujifilm_velvia_50", "fujifilm_velvia_vivid",
        }
        self.assertEqual({FILMS[index] for index in indices}, expected)
        self.assertIn("process = if (index in scanNegativeStocks) 1 else 0", source)
        self.assertIn("scanNegativeInvert = false", source)
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertIn("import com.unspektrawesome.spektra.SpektraLook", tray)
        self.assertIn("update(SpektraLook.stock(p, it))", tray)
        self.assertNotIn("update(p.copy(film = it))", tray)
        # Keep the advanced output mode an explicit user override after selection.
        self.assertIn("update(p.copy(process = it))", tray)

    def test_all_bundled_languages_cover_stock_labels_and_fragments(self):
        # Run the same extraction/validation as Gradle's generateLanguageCatalog task.
        tool = MAIN.parents[2] / "tools/language_catalog.py"
        spec = importlib.util.spec_from_file_location("language_catalog", tool)
        catalog = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(catalog)
        entries, _ = catalog.catalog(MAIN / "java")
        entries.update(dict.fromkeys(catalog.native_messages(MAIN / "cpp")))
        for code, name in catalog.BUNDLED_LANGUAGES.items():
            with self.subTest(language=code):
                body = json.loads((MAIN / "languages" / f"{code}.json").read_text(encoding="utf-8"))
                catalog.validate_translation(body, entries, name)

    def test_native_fallback_counts_match_generator(self):
        source = (MAIN / "cpp/spektrafilm/src/SpektraProfileCurves.h").read_text()
        for name, expected in (("FilmCount", len(FILMS)), ("PaperCount", len(PAPERS)),
                               ("DefaultFilmIndex", DEFAULT_FILM_INDEX), ("DefaultPaperIndex", DEFAULT_PAPER_INDEX)):
            actual = int(re.search(rf"kSpektra{name} = (\d+)", source)[1])
            self.assertEqual(actual, expected)


if __name__ == "__main__":
    unittest.main()
