"""Writes simple Word (.docx) documents with the Python standard library only.

The input is plain text using a few markers, one block per line group:

    # Title            ## Heading         ### Sub-heading
    - bullet item      | table | row |    ```  code block  ```
    plain lines        (joined into one paragraph; a blank line ends it)
    #### Label:        a bold label line, such as "Headers:"
    !kv                the next table has no header row; its first column is a shaded label
    !center text       a centred line
    !pagebreak         start a new page
    ```request / ```response   a light (request) or dark (response) code box

Inside text, `code` is shown in a fixed-width font, **bold** in bold, and
[label](target) as just the label.
"""
import datetime
import re
import struct
import zipfile
from xml.sax.saxutils import escape

# A4 with 2 cm margins, in twentieths of a point.
PAGE_W, PAGE_H, MARGIN = 11906, 16838, 1134
TEXT_W = PAGE_W - 2 * MARGIN
INK, ACCENT, BORDER, HEAD_FILL, CODE_FILL = "14293D", "8F3B1A", "A9C2E0", "1F4E79", "F3F3F3"
ROW_FILL, LABEL_FILL, DARK_FILL, CODE_BORDER = "EAF1F8", "DCE9F5", "2B2B2B", "D9D9D9"
FONT, MONO = "Arial", "Courier New"

INLINE = re.compile(r"`([^`]+)`|\*\*([^*]+)\*\*|\[([^\]]+)\]\([^)]+\)")


def _t(text):
    return f'<w:t xml:space="preserve">{escape(text)}</w:t>'


def _run(text, bold=False, mono=False, color=None, size=None):
    props = ""
    if mono:
        props += f'<w:rFonts w:ascii="{MONO}" w:hAnsi="{MONO}" w:cs="{MONO}"/>'
    if bold:
        props += "<w:b/>"
    if color:
        props += f'<w:color w:val="{color}"/>'
    if size:
        props += f'<w:sz w:val="{size}"/><w:szCs w:val="{size}"/>'
    return f"<w:r>{'<w:rPr>' + props + '</w:rPr>' if props else ''}{_t(text)}</w:r>"


def _inline(text, bold=False, color=None, size=None):
    """Runs for one line of text; each code span stays a single run so it can be searched for."""
    runs, pos = [], 0
    for match in INLINE.finditer(text):
        if match.start() > pos:
            runs.append(_run(text[pos:match.start()], bold, color=color, size=size))
        code, strong, label = match.groups()
        if code is not None:
            runs.append(_run(code, bold, mono=True, color=color or ACCENT, size=size or 19))
        elif strong is not None:
            runs.append(_run(strong, True, color=color, size=size))
        else:
            runs.append(_run(label, bold, color=color, size=size))
        pos = match.end()
    if pos < len(text):
        runs.append(_run(text[pos:], bold, color=color, size=size))
    return "".join(runs)


def _para(content, style=None, extra=""):
    props = (f'<w:pStyle w:val="{style}"/>' if style else "") + extra
    return f"<w:p>{'<w:pPr>' + props + '</w:pPr>' if props else ''}{content}</w:p>"


def _column_widths(rows):
    columns = len(rows[0])
    weights = []
    for i in range(columns):
        longest = max(len(row[i]) if i < len(row) else 0 for row in rows)
        weights.append(min(max(longest, 8), 40))
    total = sum(weights)
    widths = [int(TEXT_W * w / total) for w in weights]
    widths[-1] += TEXT_W - sum(widths)
    return widths


def _table(rows, key_value=False):
    widths = _column_widths(rows)
    if key_value:
        widths = [int(TEXT_W * 0.24), TEXT_W - int(TEXT_W * 0.24)]
    grid = "".join(f'<w:gridCol w:w="{w}"/>' for w in widths)
    border = f'w:val="single" w:sz="4" w:space="0" w:color="{BORDER}"'
    xml = [
        "<w:tbl><w:tblPr>",
        f'<w:tblW w:w="{TEXT_W}" w:type="dxa"/>',
        "<w:tblBorders>" + "".join(f"<w:{side} {border}/>" for side in
                                   ("top", "left", "bottom", "right", "insideH", "insideV")) + "</w:tblBorders>",
        '<w:tblLayout w:type="fixed"/>',
        '<w:tblCellMar><w:top w:w="60" w:type="dxa"/><w:left w:w="100" w:type="dxa"/>'
        '<w:bottom w:w="60" w:type="dxa"/><w:right w:w="100" w:type="dxa"/></w:tblCellMar>',
        f'<w:tblLook w:val="04A0" w:firstRow="1"/></w:tblPr><w:tblGrid>{grid}</w:tblGrid>',
    ]
    for index, row in enumerate(rows):
        header = index == 0 and not key_value
        xml.append("<w:tr>" + ('<w:trPr><w:tblHeader/><w:cantSplit/></w:trPr>' if header else
                               "<w:trPr><w:cantSplit/></w:trPr>"))
        for col, width in enumerate(widths):
            text = row[col] if col < len(row) else ""
            label = key_value and col == 0
            fill = HEAD_FILL if header else LABEL_FILL if label else None if key_value else ROW_FILL
            shade = f'<w:shd w:val="clear" w:color="auto" w:fill="{fill}"/>' if fill else ""
            runs = _inline(text, bold=header, color="FFFFFF" if header else None, size=18 if not key_value else 19)
            xml.append(f'<w:tc><w:tcPr><w:tcW w:w="{width}" w:type="dxa"/>{shade}</w:tcPr>'
                       f'{_para(runs, "TableText")}</w:tc>')
        xml.append("</w:tr>")
    xml.append("</w:tbl>")
    xml.append(_para("", "Spacer"))
    return "".join(xml)


def _code_box(code_lines, dark):
    """A one-cell shaded table holding the code; it can run across pages."""
    fill, border = (DARK_FILL, DARK_FILL) if dark else (CODE_FILL, CODE_BORDER)
    edge = f'w:val="single" w:sz="4" w:space="0" w:color="{border}"'
    lines = "".join(_para(_run(line, bold=dark, mono=True, color="FFFFFF" if dark else None), "Code")
                    for line in code_lines) or _para("", "Code")
    return (
        f'<w:tbl><w:tblPr><w:tblW w:w="{TEXT_W}" w:type="dxa"/><w:tblBorders>'
        + "".join(f"<w:{side} {edge}/>" for side in ("top", "left", "bottom", "right"))
        + '</w:tblBorders><w:tblLayout w:type="fixed"/><w:tblCellMar><w:top w:w="100" w:type="dxa"/>'
        '<w:left w:w="140" w:type="dxa"/><w:bottom w:w="100" w:type="dxa"/><w:right w:w="140" w:type="dxa"/>'
        f'</w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w="{TEXT_W}"/></w:tblGrid><w:tr><w:tc><w:tcPr>'
        f'<w:tcW w:w="{TEXT_W}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="{fill}"/></w:tcPr>'
        f'{lines}</w:tc></w:tr></w:tbl>' + _para("", "Spacer"))


def _cells(line):
    return [cell.strip() for cell in line.strip().strip("|").split("|")]


def body_xml(text):
    """Turns the marked-up text into the body of word/document.xml."""
    out, paragraph, lines = [], [], text.splitlines()
    key_value_next = False

    def flush():
        if paragraph:
            out.append(_para(_inline(" ".join(paragraph))))
            paragraph.clear()

    i = 0
    while i < len(lines):
        line = lines[i]
        stripped = line.strip()
        if stripped.startswith("```"):
            flush()
            dark = stripped[3:].strip() == "response"
            i += 1
            code = []
            while i < len(lines) and not lines[i].strip().startswith("```"):
                code.append(lines[i])
                i += 1
            out.append(_code_box(code, dark))
        elif stripped == "!kv":
            flush()
            key_value_next = True
        elif stripped == "!pagebreak":
            flush()
            out.append('<w:p><w:r><w:br w:type="page"/></w:r></w:p>')
        elif stripped.startswith("!center "):
            flush()
            out.append(_para(_inline(stripped[len("!center "):]), "Centered"))
        elif stripped.startswith("|"):
            flush()
            rows = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                if not re.fullmatch(r"[|\-: ]+", lines[i].strip()):
                    rows.append(_cells(lines[i]))
                i += 1
            out.append(_table(rows, key_value_next))
            key_value_next = False
            continue
        elif stripped.startswith("#"):
            flush()
            level = len(stripped) - len(stripped.lstrip("#"))
            style = {1: "Heading1", 2: "Heading2", 3: "Heading3"}.get(level, "Label")
            out.append(_para(_inline(stripped[level:].strip()), style))
        elif stripped.startswith("- "):
            flush()
            item = [stripped[2:]]
            while i + 1 < len(lines) and lines[i + 1].startswith("  ") and lines[i + 1].strip() \
                    and not lines[i + 1].strip().startswith("- "):
                i += 1
                item.append(lines[i].strip())
            out.append(_para(_inline(" ".join(item)), "ListBullet",
                             '<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>'))
        elif not stripped:
            flush()
        else:
            paragraph.append(stripped)
        i += 1
    flush()
    return "".join(out)


def _png_size(png):
    width, height = struct.unpack(">II", png[16:24])
    return width, height


def _logo_header(png):
    width, height = _png_size(png)
    cx = 1554480  # 1.7 inch
    cy = int(cx * height / width)
    return (
        '<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" '
        'xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
        'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
        'xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">'
        '<w:p><w:pPr><w:pStyle w:val="Header"/><w:jc w:val="right"/></w:pPr><w:r><w:drawing>'
        f'<wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{cx}" cy="{cy}"/>'
        '<wp:docPr id="1" name="Tejas Financial Planner logo" descr="Tejas Financial Planner logo"/>'
        '<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">'
        '<pic:pic><pic:nvPicPr><pic:cNvPr id="1" name="logo.png"/><pic:cNvPicPr/></pic:nvPicPr>'
        '<pic:blipFill><a:blip r:embed="rIdLogo"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>'
        f'<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
        '<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>'
        '</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p></w:hdr>'
    )


def _footer(title):
    field = ('<w:r><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:instrText xml:space="preserve"> PAGE '
             '</w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r>'
             f'{_run("1")}<w:r><w:fldChar w:fldCharType="end"/></w:r>')
    return ('<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
            '<w:p><w:pPr><w:pStyle w:val="Footer"/><w:jc w:val="center"/></w:pPr>'
            f'{_run(title + "  |  Page ")}{field}</w:p></w:ftr>')


def _style(style_id, name, run="", para="", based="Normal", kind="paragraph"):
    return (f'<w:style w:type="{kind}" w:styleId="{style_id}"><w:name w:val="{name}"/>'
            f'<w:basedOn w:val="{based}"/><w:qFormat/><w:pPr>{para}</w:pPr><w:rPr>{run}</w:rPr></w:style>')


def _styles():
    fonts = f'<w:rFonts w:ascii="{FONT}" w:hAnsi="{FONT}" w:eastAsia="{FONT}" w:cs="{FONT}"/>'
    heading = lambda size, before, after, level, color: (  # noqa: E731
        f'{fonts}<w:b/><w:color w:val="{color}"/><w:sz w:val="{size}"/><w:szCs w:val="{size}"/>',
        f'<w:keepNext/><w:spacing w:before="{before}" w:after="{after}"/><w:outlineLvl w:val="{level}"/>')
    h1, h2, h3 = heading(32, 360, 160, 0, INK), heading(26, 300, 120, 1, ACCENT), heading(22, 240, 100, 2, INK)
    return (
        '<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
        f'<w:docDefaults><w:rPrDefault><w:rPr>{fonts}<w:color w:val="222222"/><w:sz w:val="21"/>'
        '<w:szCs w:val="21"/><w:lang w:val="en-IN"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>'
        '<w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>'
        '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/>'
        f'<w:rPr>{fonts}</w:rPr></w:style>'
        + _style("Title", "Title", f'{fonts}<w:b/><w:color w:val="{INK}"/><w:sz w:val="44"/><w:szCs w:val="44"/>',
                 '<w:jc w:val="center"/><w:spacing w:before="120" w:after="80"/>')
        + _style("Subtitle", "Subtitle", f'{fonts}<w:b/><w:color w:val="222222"/><w:sz w:val="24"/>',
                 '<w:jc w:val="center"/><w:spacing w:before="0" w:after="60"/>')
        + _style("Centered", "Centered", "", '<w:jc w:val="center"/><w:spacing w:before="0" w:after="60"/>')
        + _style("Label", "Label", f'{fonts}<w:b/><w:color w:val="222222"/><w:sz w:val="21"/>',
                 '<w:keepNext/><w:spacing w:before="200" w:after="80"/>')
        + _style("Heading1", "heading 1", h1[0], h1[1])
        + _style("Heading2", "heading 2", h2[0], h2[1])
        + _style("Heading3", "heading 3", h3[0], h3[1])
        + _style("ListBullet", "List Bullet", "", '<w:spacing w:after="60"/><w:ind w:left="360" w:hanging="240"/>')
        + _style("Code", "Code", f'<w:rFonts w:ascii="{MONO}" w:hAnsi="{MONO}"/><w:sz w:val="16"/>',
                 '<w:spacing w:after="0" w:line="240" w:lineRule="auto"/>')
        + _style("TableText", "Table Text", "", '<w:spacing w:after="0" w:line="240" w:lineRule="auto"/>')
        + _style("Spacer", "Spacer", '<w:sz w:val="8"/>', '<w:spacing w:after="0"/>')
        + _style("Header", "header", "", '<w:spacing w:after="0"/>')
        + _style("Footer", "footer", f'<w:color w:val="777777"/><w:sz w:val="16"/>', '<w:spacing w:after="0"/>')
        + "</w:styles>"
    )


NUMBERING = (
    '<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
    '<w:abstractNum w:abstractNumId="0"><w:multiLevelType w:val="singleLevel"/>'
    '<w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/>'
    '<w:lvlJc w:val="left"/><w:pPr><w:ind w:left="360" w:hanging="240"/></w:pPr>'
    f'<w:rPr><w:rFonts w:ascii="{FONT}" w:hAnsi="{FONT}"/><w:color w:val="{ACCENT}"/></w:rPr></w:lvl>'
    '</w:abstractNum><w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num></w:numbering>'
)

CONTENT_TYPES = (
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
    '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
    '<Default Extension="xml" ContentType="application/xml"/>'
    '<Default Extension="png" ContentType="image/png"/>'
    '<Override PartName="/word/document.xml" '
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>'
    '<Override PartName="/word/styles.xml" '
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>'
    '<Override PartName="/word/numbering.xml" '
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>'
    '<Override PartName="/word/header1.xml" '
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>'
    '<Override PartName="/word/footer1.xml" '
    'ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>'
    '<Override PartName="/docProps/core.xml" '
    'ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>'
    '</Types>'
)

PACKAGE_RELS = (
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
    '<Relationship Id="rId1" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" '
    'Target="word/document.xml"/>'
    '<Relationship Id="rId2" '
    'Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" '
    'Target="docProps/core.xml"/></Relationships>'
)

DOCUMENT_RELS = (
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
    '<Relationship Id="rIdStyles" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>'
    '<Relationship Id="rIdNumbering" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>'
    '<Relationship Id="rIdHeader" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>'
    '<Relationship Id="rIdFooter" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>'
    '</Relationships>'
)

HEADER_RELS = (
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
    '<Relationship Id="rIdLogo" '
    'Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/logo.png"/>'
    '</Relationships>'
)


def write(path, title, subtitle, text, logo_png, version_date=None):
    """Writes one .docx: title block, then the marked-up text; logo in the header, page numbers below."""
    day = version_date or datetime.date.today()
    heading = (_para(_inline(title), "Title") + _para(_inline(subtitle), "Subtitle"))
    section = (f'<w:sectPr><w:headerReference w:type="default" r:id="rIdHeader"/>'
               f'<w:footerReference w:type="default" r:id="rIdFooter"/>'
               f'<w:pgSz w:w="{PAGE_W}" w:h="{PAGE_H}"/>'
               f'<w:pgMar w:top="1418" w:right="{MARGIN}" w:bottom="1134" w:left="{MARGIN}" '
               'w:header="567" w:footer="567" w:gutter="0"/></w:sectPr>')
    document = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
        'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">'
        f'<w:body>{heading}{body_xml(text)}{section}</w:body></w:document>'
    )
    core = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" '
        'xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" '
        'xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">'
        f'<dc:title>{escape(title)}</dc:title><dc:creator>Tejas Financial Planner</dc:creator>'
        f'<dcterms:modified xsi:type="dcterms:W3CDTF">{day.isoformat()}T00:00:00Z</dcterms:modified>'
        '</cp:coreProperties>'
    )
    xml_head = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    fixed = (2026, 1, 1, 0, 0, 0)  # stable zip timestamps, so regenerating unchanged docs gives the same bytes
    parts = [
        ("[Content_Types].xml", CONTENT_TYPES), ("_rels/.rels", PACKAGE_RELS),
        ("docProps/core.xml", core), ("word/document.xml", document),
        ("word/styles.xml", xml_head + _styles()), ("word/numbering.xml", xml_head + NUMBERING),
        ("word/header1.xml", xml_head + _logo_header(logo_png)), ("word/footer1.xml", xml_head + _footer(title)),
        ("word/_rels/document.xml.rels", DOCUMENT_RELS), ("word/_rels/header1.xml.rels", HEADER_RELS),
    ]
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as docx:
        for name, xml in parts:
            docx.writestr(zipfile.ZipInfo(name, fixed), xml.encode("utf-8"), zipfile.ZIP_DEFLATED)
        docx.writestr(zipfile.ZipInfo("word/media/logo.png", fixed), logo_png, zipfile.ZIP_DEFLATED)
