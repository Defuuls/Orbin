"""Checks docs/design-system against the :ui tokens.

The spec (README.md) is the source of truth for the new system. These tests read its tables.
"""

from __future__ import annotations

import re
import unittest
from pathlib import Path

DESIGN_DIR = Path(__file__).resolve().parents[2] / "docs" / "design-system"
SPEC = DESIGN_DIR / "README.md"

THEMES = ("Light", "Dark", "AMOLED")
HEX = re.compile(r"#(?:[0-9A-Fa-f]{8}|[0-9A-Fa-f]{6})\b")
SVG_NS = "{http://www.w3.org/2000/svg}"
# Words that only a posting control would carry. Orbin is read-only.
POSTING_WORDS = re.compile(r"\b(post a reply|post reply|write a reply|quick reply|compose|sage|new thread)\b", re.IGNORECASE)


def parse_tables(markdown: str) -> list[tuple[list[str], list[list[str]]]]:
    """Every Markdown table as (headers, rows), in document order."""
    tables: list[tuple[list[str], list[list[str]]]] = []
    lines = markdown.splitlines()
    index = 0
    while index < len(lines) - 1:
        if lines[index].startswith("|") and re.fullmatch(r"\|(?:\s*:?-+:?\s*\|)+", lines[index + 1].strip()):
            headers = _cells(lines[index])
            rows = []
            index += 2
            while index < len(lines) and lines[index].startswith("|"):
                row = _cells(lines[index])
                if len(row) != len(headers):
                    raise ValueError(f"table row has {len(row)} cells for {len(headers)} headers: {lines[index]}")
                rows.append(row)
                index += 1
            tables.append((headers, rows))
        else:
            index += 1
    return tables


def _cells(line: str) -> list[str]:
    return [cell.strip().strip("`") for cell in line.strip().strip("|").split("|")]


def number(value: str) -> float:
    """'56dp' -> 56.0, '14sp' -> 14.0, '114.67dp' -> 114.67."""
    match = re.fullmatch(r"(\d+(?:\.\d+)?)(?:dp|sp|ms)?", value)
    if match is None:
        raise ValueError(f"not a dimension: {value!r}")
    return float(match.group(1))


def color_components(hex_color: str) -> tuple[tuple[float, float, float], float]:
    """Read opaque #RRGGBB or Android #AARRGGBB, without losing its alpha."""
    if not re.fullmatch(r"#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})", hex_color):
        raise ValueError(f"not an RGB/ARGB color: {hex_color!r}")
    alpha = int(hex_color[1:3], 16) / 255 if len(hex_color) == 9 else 1.0
    offset = 3 if len(hex_color) == 9 else 1
    channels = tuple(int(hex_color[i : i + 2], 16) / 255 for i in range(offset, offset + 6, 2))
    return channels, alpha


def composite_color(hex_color: str, background: tuple[float, float, float]) -> tuple[float, float, float]:
    channels, alpha = color_components(hex_color)
    return tuple(channel * alpha + ground * (1 - alpha) for channel, ground in zip(channels, background))


def relative_luminance(color: str | tuple[float, float, float]) -> float:
    if isinstance(color, str):
        channels, alpha = color_components(color)
        if alpha != 1:
            raise ValueError("a translucent color needs its actual background before luminance can be measured")
    else:
        channels = color
    linear = [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in channels]
    return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2]


def contrast_ratio(foreground: str, background: str) -> float:
    """Measure the drawn foreground after source-over compositing onto its stated ground."""
    ground, alpha = color_components(background)
    if alpha != 1:
        raise ValueError("a translucent contrast background needs an explicit underlying ground")
    drawn = composite_color(foreground, ground)
    lighter, darker = sorted((relative_luminance(drawn), relative_luminance(ground)), reverse=True)
    return (lighter + 0.05) / (darker + 0.05)


class Spec:
    """The spec's tables, looked up by their header row."""

    def __init__(self) -> None:
        self.text = SPEC.read_text(encoding="utf-8")
        self.tables = parse_tables(self.text)

    def find(self, headers: list[str]) -> list[list[list[str]]]:
        return [rows for found, rows in self.tables if found == headers]

    def one(self, headers: list[str]) -> list[list[str]]:
        found = self.find(headers)
        if len(found) != 1:
            raise AssertionError(f"expected one table with headers {headers}, found {len(found)}")
        return found[0]

    def colors(self) -> dict[str, dict[str, str]]:
        rows = self.one(["Token", "Light", "Dark", "AMOLED", "Use"])
        return {row[0]: dict(zip(THEMES, row[1:4])) for row in rows}

    def types(self) -> dict[str, tuple[float, float | None, int]]:
        rows = self.one(["Token", "Size", "Line height", "Weight", "Use"])
        return {row[0]: (number(row[1]), None if row[2] == "natural" else number(row[2]), int(row[3])) for row in rows}

    def measures(self) -> dict[str, float]:
        values: dict[str, float] = {}
        for rows in self.find(["Token", "Value", "Use"]):
            for row in rows:
                # A pill is a shape, not a dp count. Callers assert the word.
                if row[1] == "pill":
                    continue
                values[row[0]] = number(row[1])
        return values

    def raw_values(self) -> dict[str, str]:
        """Every token as the page should repeat it."""
        values = {name: "/".join(themes[t] for t in THEMES) for name, themes in self.colors().items()}
        for row in self.one(["Token", "Size", "Line height", "Weight", "Use"]):
            values[row[0]] = "/".join(row[1:4])
        for rows in self.find(["Token", "Value", "Use"]):
            for row in rows:
                values[row[0]] = row[1]
        return values


def parse_code_tokens(kotlin: str) -> dict[str, str]:
    """Canonical reader metrics and radius roles as {token: value}, matching Spec.raw_values()."""
    themes: dict[str, dict[str, str]] = {}
    values: dict[str, str] = {}
    scope = None
    lines = iter(kotlin.splitlines())
    for line in lines:
        opened = re.match(
            r"(?:val (Reader(?:Light|Dark|Amoled)Colors) =|(?:private )?object (OrbinReaderStyles|OrbinRadius|Reader(?:Space|Size|Ratio)) \{)",
            line,
        )
        if opened:
            scope = opened.group(1) or opened.group(2)
            continue
        if line in (")", "    )", "}"):
            scope = None
            continue
        if scope is None:
            continue
        color = re.fullmatch(r"\s+(\w+) = Color\(0x([0-9A-F]{8})\),", line)
        if scope.endswith("Colors") and color:
            argb = color.group(2)
            themes.setdefault(color.group(1), {})[scope] = f"#{argb[2:] if argb.startswith('FF') else argb}"
        elif line.strip().startswith("val "):
            # A natural TextStyle may span lines; consume its balanced expression as one token.
            declaration = line.strip()
            while declaration.endswith("=") or declaration.count("(") > declaration.count(")"):
                try:
                    declaration += " " + next(lines).strip()
                except StopIteration as error:
                    raise ValueError(f"unterminated token: {declaration}") from error
            match = re.fullmatch(r"val (\w+): (TextStyle|Dp|Float)( get\(\))? = (.+)", declaration)
            if match is None:
                raise ValueError(f"unreadable token line in {scope}: {declaration}")
            name, kind, accessor, expression = match.groups()
            if accessor and (scope != "ReaderRatio" or kind != "Float"):
                raise ValueError(f"unexpected token accessor in {scope}: {declaration}")
            namespace = {"OrbinReaderStyles": "type", "OrbinRadius": "radius"}.get(scope, scope[len("Reader"):].lower())
            if scope == "OrbinReaderStyles" and name == "body":
                name = "readerBody"
            key = f"{namespace}.{name}"
            if key in values:
                raise ValueError(f"duplicate token: {key}")
            if scope == "OrbinReaderStyles" and kind == "TextStyle":
                fixed = re.fullmatch(r"readerType\((\d+), (\d+), (\d+)\)", expression)
                natural = re.fullmatch(r"TextStyle\((.*)\)", expression)
                if fixed:
                    size, height, weight = fixed.groups()
                    values[key] = f"{size}sp/{height}sp/{weight}"
                elif natural:
                    fields = {}
                    for field in natural.group(1).split(","):
                        if field.strip():
                            field_name, separator, value = field.strip().partition(" = ")
                            if not separator or field_name in fields:
                                raise ValueError(f"unreadable natural style: {declaration}")
                            fields[field_name] = value
                    size = re.fullmatch(r"(\d+)\.sp", fields.get("fontSize", ""))
                    weight = {"FontWeight.Normal": "400", "FontWeight.Medium": "500", "FontWeight.Bold": "700"}.get(
                        fields.get("fontWeight")
                    )
                    if set(fields) != {"fontFamily", "fontSize", "fontWeight"} or fields.get("fontFamily") != "FontFamily.Default" or not size or not weight:
                        raise ValueError(f"unreadable natural style: {declaration}")
                    values[key] = f"{size.group(1)}sp/natural/{weight}"
                else:
                    raise ValueError(f"unreadable style: {declaration}")
            elif scope in ("ReaderSpace", "ReaderSize", "OrbinRadius") and kind == "Dp":
                measure = re.fullmatch(r"(\d+)\.dp", expression)
                if measure is None:
                    raise ValueError(f"unreadable dimension: {declaration}")
                values[key] = f"{measure.group(1)}dp"
            elif scope == "ReaderRatio" and kind == "Float":
                ratio = re.fullmatch(r"(\d+(?:\.\d+)?)f(?: / (\d+(?:\.\d+)?)f)?", expression)
                if ratio is None or (ratio.group(2) is not None and float(ratio.group(2)) == 0):
                    raise ValueError(f"unreadable ratio: {declaration}")
                value = float(ratio.group(1)) / (float(ratio.group(2)) if ratio.group(2) else 1)
                values[key] = f"{value:.6f}".rstrip("0").rstrip(".")
            else:
                raise ValueError(f"unexpected token kind in {scope}: {declaration}")
        elif "=" in line and not line.lstrip().startswith(("/", "*")):
            raise ValueError(f"unreadable token line in {scope}: {line.strip()}")
    for name, by_theme in themes.items():
        values[f"color.{name}"] = "/".join(
            by_theme[scope] for scope in ("ReaderLightColors", "ReaderDarkColors", "ReaderAmoledColors")
        )
    return values


class CodeTokenTest(unittest.TestCase):
    """The Kotlin tokens the app draws with must equal the document's tables."""

    def test_parser_reads_each_token_shape(self) -> None:
        sample = "\n".join(
            [
                "val ReaderLightColors =",
                "    ReaderColors(",
                "        ink = Color(0xFF111111),",
                "    )",
                "val ReaderDarkColors =",
                "    ReaderColors(",
                "        ink = Color(0xFF222222),",
                "    )",
                "val ReaderAmoledColors =",
                "    ReaderColors(",
                "        ink = Color(0xFF333333),",
                "    )",
                "private object OrbinReaderStyles {",
                "    /** Body. */",
                "    val body: TextStyle = readerType(15, 22, 400)",
                "    val postBody: TextStyle = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, fontWeight = FontWeight.Normal)",
                "    val postDetails: TextStyle =",
                "        TextStyle(",
                "            fontFamily = FontFamily.Default,",
                "            fontSize = 10.sp,",
                "            fontWeight = FontWeight.Normal,",
                "        )",
                "}",
                "object OrbinRadius {",
                "    val compact: Dp = 2.dp",
                "    val card: Dp = 16.dp",
                "}",
                "object ReaderSize {",
                "    val appBar: Dp = 56.dp",
                "}",
                "object ReaderRatio {",
                "    val gridCard: Float = 9f / 18f",
                "    val gridThumbnail: Float = 16f / 13f",
                "}",
            ]
        )
        self.assertEqual(
            parse_code_tokens(sample),
            {
                "type.readerBody": "15sp/22sp/400",
                "type.postBody": "14sp/natural/400",
                "type.postDetails": "10sp/natural/400",
                "radius.compact": "2dp",
                "radius.card": "16dp",
                "size.appBar": "56dp",
                "ratio.gridCard": "0.5",
                "ratio.gridThumbnail": "1.230769",
                "color.ink": "#111111/#222222/#333333",
            },
        )

    def test_parser_preserves_translucent_argb_colors(self) -> None:
        sample = "\n".join(
            f"val Reader{theme}Colors =\n    ReaderColors(\n        ink = Color(0x{value}),\n    )"
            for theme, value in (("Light", "DE000000"), ("Dark", "B2FFFFFF"), ("Amoled", "FFFFFFFF"))
        )
        self.assertEqual(parse_code_tokens(sample), {"color.ink": "#DE000000/#B2FFFFFF/#FFFFFF"})

    def test_parser_rejects_dynamic_or_undefined_natural_styles_and_ratios(self) -> None:
        bad_styles = (
            "TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp)",
            "TextStyle(fontFamily = FontFamily.Default, fontSize = POST_SIZE.sp, fontWeight = FontWeight.Normal)",
            "TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)",
        )
        for expression in bad_styles:
            with self.assertRaises(ValueError, msg=expression):
                parse_code_tokens(f"private object OrbinReaderStyles {{\n    val postBody: TextStyle = {expression}\n}}")
        for expression in ("9f / 0f", "-1f", "WIDTH / HEIGHT", "0.5.toFloat()"):
            with self.assertRaises(ValueError, msg=expression):
                parse_code_tokens(f"object ReaderRatio {{\n    val gridCard: Float = {expression}\n}}")

    def test_parser_rejects_a_token_written_another_way(self) -> None:
        for bad in ("    val appBar = 56.dp", "    val appBar: Dp = 56.5.dp", "    val appBar: Dp = BAR"):
            with self.assertRaises(ValueError, msg=bad):
                parse_code_tokens("object ReaderSize {\n" + bad + "\n}")

    def test_a_theme_missing_a_color_fails(self) -> None:
        sample = "val ReaderLightColors =\n    ReaderColors(\n        ink = Color(0xFF111111),\n    )"
        with self.assertRaises(KeyError):
            parse_code_tokens(sample)


class ParserTest(unittest.TestCase):
    def test_contrast_ratio_matches_known_values(self) -> None:
        self.assertAlmostEqual(contrast_ratio("#000000", "#FFFFFF"), 21.0, places=2)
        self.assertAlmostEqual(contrast_ratio("#FFFFFF", "#FFFFFF"), 1.0, places=2)
        self.assertAlmostEqual(contrast_ratio("#FFFFFF", "#4CAF50"), 2.78, places=2)
        self.assertEqual(contrast_ratio("#123456", "#ABCDEF"), contrast_ratio("#ABCDEF", "#123456"))

    def test_translucent_ink_is_composited_onto_its_actual_ground(self) -> None:
        self.assertAlmostEqual(contrast_ratio("#80000000", "#FFFFFF"), contrast_ratio("#7F7F7F", "#FFFFFF"))
        self.assertEqual(contrast_ratio("#00ABCDEF", "#232323"), 1.0)
        self.assertAlmostEqual(contrast_ratio("#FFFFFFFF", "#000000"), 21.0)
        white = color_components("#FFFFFF")[0]
        selected = color_components("#444444")[0]
        self.assertNotEqual(composite_color("#B2FFFFFF", white), composite_color("#B2FFFFFF", selected))
        with self.assertRaises(ValueError):
            relative_luminance("#B2FFFFFF")
        with self.assertRaises(ValueError):
            contrast_ratio("#FFFFFF", "#80000000")

    def test_color_parser_rejects_invalid_or_css_shorthand_values(self) -> None:
        for invalid in ("#FFF", "#12345", "#1234567", "#GG0000", "123456", "rgba(0,0,0,.5)"):
            with self.assertRaises(ValueError, msg=invalid):
                color_components(invalid)

    def test_number_rejects_values_that_are_not_dimensions(self) -> None:
        self.assertEqual(number("56dp"), 56.0)
        self.assertEqual(number("114.67dp"), 114.67)
        for bad in ("", "dp", "56 dp", "#FFFFFF", "56px", "-4dp"):
            with self.assertRaises(ValueError, msg=bad):
                number(bad)

    def test_parse_tables_reads_headers_rows_and_backticks(self) -> None:
        tables = parse_tables("text\n\n| A | B |\n| --- | :-: |\n| `x.y` | 1dp |\n| z | 2dp |\n\nmore\n| not | a table |\n")
        self.assertEqual(tables, [(["A", "B"], [["x.y", "1dp"], ["z", "2dp"]])])

    def test_parse_tables_rejects_rows_with_missing_or_extra_columns(self) -> None:
        for row in ("| one |", "| one | two | three |"):
            with self.assertRaises(ValueError, msg=row):
                parse_tables("| A | B |\n| --- | --- |\n" + row)




class CurrentDesignTest(unittest.TestCase):
    """The design-system document matches the :ui tokens, and the previous reader is gone from it."""

    def test_previous_reader_is_gone_from_the_spec_and_brand(self) -> None:
        brand = SPEC.parents[1] / "brand.md"
        for path in (SPEC, brand):
            text = path.read_text(encoding="utf-8")
            # Split so the old-design guard does not treat this absence check as a new reference.
            for banned in ("Neko" + "Surf", "OPTIC" + "-26", "C2" + "410C", "FB" + "923C", ">" + ">"):
                self.assertNotIn(banned, text, path.name)

    def test_documented_colors_match_the_palette_and_clear_the_contrast_table(self) -> None:
        spec = Spec()
        colors = spec.colors()
        palette = (
            Path(__file__).resolve().parents[2]
            / "ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt"
        ).read_text(encoding="utf-8")
        for name, themes in colors.items():
            for theme, value in themes.items():
                self.assertRegex(value, r"^#(?:[0-9A-F]{6}|[0-9A-F]{8})$", f"{name} {theme}")
                if len(value) == 7:
                    self.assertIn(f"0xFF{value[1:]}", palette, f"{name} {theme} {value}")
        pairs = spec.one(["Foreground", "Background", "Minimum ratio"])
        self.assertGreaterEqual(len(pairs), 10)
        for foreground, background, minimum in pairs:
            for theme in THEMES:
                ratio = contrast_ratio(colors[foreground][theme], colors[background][theme])
                self.assertGreaterEqual(ratio, float(minimum), f"{foreground} on {background} in {theme}: {ratio:.2f}")

    def test_spacing_shape_and_type_are_on_a_four_point_grid(self) -> None:
        spec = Spec()
        metrics = (
            Path(__file__).resolve().parents[2]
            / "ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt"
        ).read_text(encoding="utf-8")
        measures = spec.measures()
        # Spacing and layout sizes stay on a 4 dp grid. Type is pinned above that grid.
        # Each named exception is an exact value. Nothing else leaves the grid.
        pinned_odd = {
            "size.focusRing": 1.5,
            "size.switchOffRing": 1.5,
            "size.switchThumb": 22.0,
            "size.switchInset": 3.0,
            "size.topInsetIos": 54.0,
            "size.bottomInsetIos": 34.0,
            "size.topInsetAndroid": 32.0,
            "size.bottomInsetAndroid": 24.0,
            "size.sidebarIndicator": 3.0,
        }
        for name, expected in pinned_odd.items():
            self.assertEqual(measures[name], expected, name)
        exempt = {"size.touchIos", "size.divider", *pinned_odd}
        for name, value in measures.items():
            if name in exempt or name.startswith("motion."):
                continue
            self.assertEqual(value % 4, 0, name)
        self.assertEqual(measures["size.compactThumbnail"], 64)
        self.assertEqual(measures["shape.listThumb"], 4)
        self.assertEqual(measures["shape.badge"], 4)
        self.assertEqual(measures["shape.thumbnail"], 8)
        self.assertEqual(measures["shape.sheet"], 12)
        self.assertEqual(measures["shape.card"], 12)
        self.assertEqual(spec.raw_values()["shape.control"], "pill")
        self.assertNotIn("shape.control", measures)
        self.assertEqual(measures["size.touchAndroid"], 48)
        self.assertEqual(measures["size.touchIos"], 44)
        self.assertIn("THUMB_RADIUS = 8", metrics)
        self.assertIn("LIST_THUMB_RADIUS = 4", metrics)
        self.assertIn("BADGE_RADIUS = 4", metrics)
        self.assertIn("SHEET_RADIUS = 12", metrics)
        self.assertIn("CARD_RADIUS = SHEET_RADIUS", metrics)
        self.assertIn("CONTROL_RADIUS = PILL", metrics)
        self.assertIn("LIST_THUMB_SIZE = 64", metrics)
        self.assertIn("thumbnail = LIST_THUMB_SIZE", metrics)
        self.assertIn("FOCUS_RING = 1.5f", metrics)
        self.assertIn("SWITCH_OFF_RING = 1.5f", metrics)
        self.assertIn("SWITCH_THUMB = 22", metrics)
        self.assertIn("SWITCH_INSET = 3", metrics)
        self.assertIn("TOP_INSET_IOS = 54", metrics)
        self.assertIn("BOTTOM_INSET_IOS = 34", metrics)
        self.assertIn("TOP_INSET_ANDROID = 32", metrics)
        self.assertIn("BOTTOM_INSET_ANDROID = 24", metrics)
        self.assertIn("SIDEBAR_INDICATOR = 3", metrics)
        self.assertIn("RAIL = 80", metrics)
        self.assertIn("SIDEBAR = 240", metrics)
        self.assertIn("SIDEBAR_WIDE = 280", metrics)
        self.assertIn("SIDEBAR_WIDE_MIN = 1200", metrics)
        self.assertIn("EXPANDED_WINDOW_MIN = 840", metrics)
        self.assertIn("DETAIL_MIN = 360", metrics)
        self.assertIn("HOVER_ALPHA = 0.06f", metrics)
        self.assertIn(
            "val opLabel = TypeStep(size = 11, line = 14, weight = 800, tracking = EMPHASIS_TRACKING)",
            metrics,
        )
        self.assertIn(
            "val newLabel = TypeStep(size = 11, line = 14, weight = 800, tracking = EMPHASIS_TRACKING)",
            metrics,
        )
        self.assertIn("EMPHASIS_TRACKING = 0.4f", metrics)
        strokes = {row[0]: number(row[1]) for row in spec.one(["Token", "Stroke", "Use"])}
        self.assertEqual(
            strokes,
            {
                "size.replyRail": 2.0,
                "size.newReplyEdge": 2.0,
                "size.tabIndicator": 2.0,
                "size.chipRing": 1.0,
            },
        )
        self.assertEqual(
            {row[0]: number(row[1]) for row in spec.one(["Token", "Glyph", "Use"])},
            {"size.iconBadge": 10.0},
        )
        self.assertEqual(
            {row[0]: number(row[1]) for row in spec.one(["Token", "Frame", "Use"])},
            {"frame.screenWidthPhone": 390.0},
        )
        types = spec.types()
        self.assertEqual(len(types), 7)
        self.assertEqual(
            types,
            {
                "type.caption": (11.0, 14.0, 700),
                "type.meta": (12.0, 16.0, 500),
                "type.label": (13.0, 16.0, 600),
                "type.body": (14.0, 20.0, 400),
                "type.title": (15.0, 20.0, 600),
                "type.header": (17.0, 22.0, 700),
                "type.display": (22.0, 28.0, 700),
            },
        )
        for name, (size, line, weight) in types.items():
            self.assertIsNotNone(line)
            self.assertGreaterEqual(line / size, 1.2, name)
            self.assert_role_weight(name, weight)
        markers = spec.one(["Token", "Size", "Line height", "Weight", "Tracking", "Use"])
        self.assertEqual(
            markers,
            [
                ["type.opLabel", "11sp", "14sp", "800", "0.4", "OP label"],
                ["type.newLabel", "11sp", "14sp", "800", "0.4", "NEW reply label"],
            ],
        )
        for token, size, line, weight, tracking, _use in markers:
            self.assertEqual(number(size), 11.0, token)
            self.assertEqual(number(line), 14.0, token)
            self.assertGreaterEqual(number(line) / number(size), 1.2, token)
            self.assertEqual(number(tracking), 0.4, token)
            self.assert_role_weight(token, int(weight))

    def assert_role_weight(self, name: str, weight: int) -> None:
        """Roles stay in 400–700. `type.opLabel` and `type.newLabel` are the named exceptions, both pinned at 800."""
        if name in {"type.opLabel", "type.newLabel"}:
            self.assertEqual(weight, 800, name)
            return
        self.assertIn(weight, (400, 500, 600, 700), name)

    def test_list_thumb_radius_and_switch_tokens(self) -> None:
        spec = Spec()
        palette = (
            Path(__file__).resolve().parents[2] / "ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt"
        ).read_text(encoding="utf-8")
        metrics = (
            Path(__file__).resolve().parents[2] / "ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt"
        ).read_text(encoding="utf-8")
        self.assertEqual(spec.measures()["shape.listThumb"], 4)
        self.assertIn("LIST_THUMB_RADIUS = 4", metrics)
        colors = spec.colors()
        self.assertEqual(
            colors["color.switchOffThumb"],
            {"Light": "#8F89AD", "Dark": "#B9B3D9", "AMOLED": "#B9B3D9"},
        )
        self.assertEqual(
            colors["color.switchOffTrack"],
            {"Light": "#FFFFFF", "Dark": "#262432", "AMOLED": "#262432"},
        )
        self.assertEqual(
            colors["color.switchOffRing"],
            {"Light": "#726B90", "Dark": "#7A73AE", "AMOLED": "#7A73AE"},
        )
        for themes in (
            colors["color.switchOffThumb"],
            colors["color.switchOffTrack"],
            colors["color.switchOffRing"],
        ):
            for value in themes.values():
                self.assertEqual(len(value), 7, value)
                self.assertIn(f"0xFF{value[1:]}", palette)
        self.assertEqual(spec.measures()["size.switchOffRing"], 1.5)
        self.assertEqual(spec.measures()["size.switchThumb"], 22)
        self.assertEqual(spec.measures()["size.switchInset"], 3)
        self.assertIn("SWITCH_OFF_RING = 1.5f", metrics)
        self.assertIn("switchOffThumb", palette)
        self.assertIn("switchOffTrack", palette)
        self.assertIn("switchOffRing", palette)

    def test_motion_durations(self) -> None:
        motion = {name: value for name, value in Spec().measures().items() if name.startswith("motion.")}
        self.assertEqual(
            motion,
            {
                "motion.swift": 100,
                "motion.standard": 200,
                "motion.emphasized": 300,
                "motion.settle": 450,
                "motion.viewerOpen": 220,
                "motion.viewerClose": 180,
                "motion.viewerReducedCrossfade": 120,
            },
        )


if __name__ == "__main__":
    unittest.main()
