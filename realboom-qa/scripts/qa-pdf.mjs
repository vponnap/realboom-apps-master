// Minimal dependency-free PDF writer for the per-run QA document (text and simple tables only, Helvetica, A4).
// Written in-house so the Jenkins Node container needs no npm install (no pdfkit). Text is Latin-1: other characters become '?'.

const PAGE_W = 595;
const PAGE_H = 842;
const MARGIN = 40;
const LINE = 12;
const CHAR_W = 0.52; // average Helvetica glyph width in em, used to wrap text

export function pdfText(value) {
  return String(value ?? '')
    .replace(/[\r\n\t]+/g, ' ')
    .replace(/[^\x20-\x7e\xa0-\xff]/g, '?')
    .replace(/\\/g, '\\\\')
    .replace(/\(/g, '\\(')
    .replace(/\)/g, '\\)');
}

/** Splits text into lines of at most maxChars characters (hard-breaks words longer than a line). */
export function wrap(text, maxChars) {
  const words = String(text ?? '').replace(/\s+/g, ' ').trim().split(' ').filter(Boolean);
  const lines = [];
  let cur = '';
  for (let w of words) {
    while (w.length > maxChars) {
      if (cur) { lines.push(cur); cur = ''; }
      lines.push(w.slice(0, maxChars));
      w = w.slice(maxChars);
    }
    if (!cur) cur = w;
    else if (cur.length + 1 + w.length <= maxChars) cur += ` ${w}`;
    else { lines.push(cur); cur = w; }
  }
  if (cur) lines.push(cur);
  return lines.length ? lines : [''];
}

export class PdfDoc {
  constructor(footer = '') {
    this.footer = footer;
    this.pages = [];
    this.y = 0;
    this.newPage();
  }

  newPage() {
    this.pages.push([]);
    this.y = PAGE_H - MARGIN;
  }

  ensure(lines) {
    if (this.y - lines * LINE < MARGIN + 14) this.newPage();
  }

  put(x, text, size, bold) {
    this.pages[this.pages.length - 1].push(`BT /${bold ? 'F2' : 'F1'} ${size} Tf ${x} ${this.y} Td (${pdfText(text)}) Tj ET`);
  }

  heading(text, size = 14) {
    this.ensure(2);
    this.y -= size + 4;
    this.put(MARGIN, text, size, true);
    this.y -= 4;
  }

  paragraph(text, size = 9) {
    const maxChars = Math.floor((PAGE_W - 2 * MARGIN) / (size * CHAR_W));
    for (const l of wrap(text, maxChars)) {
      this.ensure(1);
      this.y -= LINE;
      this.put(MARGIN, l, size, false);
    }
  }

  /** columns: [{title, width (pt), key}], rows: array of objects. Cells wrap; a row never splits across pages. */
  table(columns, rows, size = 8) {
    const header = () => {
      this.ensure(2);
      this.y -= LINE;
      let x = MARGIN;
      for (const c of columns) { this.put(x, c.title, size, true); x += c.width; }
      this.y -= 2;
    };
    header();
    for (const row of rows) {
      const cells = columns.map((c) => wrap(row[c.key], Math.max(4, Math.floor((c.width - 4) / (size * CHAR_W)))));
      const height = Math.max(...cells.map((c) => c.length));
      if (this.y - height * LINE < MARGIN + 14) { this.newPage(); header(); }
      const top = this.y;
      let x = MARGIN;
      columns.forEach((c, i) => {
        this.y = top;
        cells[i].forEach((l) => { this.y -= LINE; this.put(x, l, size, false); });
        x += c.width;
      });
      this.y = top - height * LINE - 2;
    }
  }

  /** Returns the PDF bytes. */
  build() {
    const total = this.pages.length;
    const objs = [];
    const add = (s) => { objs.push(s); return objs.length; };
    const catalog = add('');
    const pagesObj = add('');
    const f1 = add('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>');
    const f2 = add('<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>');
    const kids = [];
    this.pages.forEach((ops, i) => {
      const footer = `BT /F1 8 Tf ${MARGIN} ${MARGIN - 14} Td (${pdfText(this.footer)}) Tj ET BT /F1 8 Tf ${PAGE_W - MARGIN - 60} ${MARGIN - 14} Td (Page ${i + 1} of ${total}) Tj ET`;
      const stream = `${ops.join('\n')}\n${footer}`;
      const content = add(`<< /Length ${Buffer.byteLength(stream, 'latin1')} >>\nstream\n${stream}\nendstream`);
      kids.push(add(`<< /Type /Page /Parent ${pagesObj} 0 R /MediaBox [0 0 ${PAGE_W} ${PAGE_H}] /Resources << /Font << /F1 ${f1} 0 R /F2 ${f2} 0 R >> >> /Contents ${content} 0 R >>`));
    });
    objs[catalog - 1] = `<< /Type /Catalog /Pages ${pagesObj} 0 R >>`;
    objs[pagesObj - 1] = `<< /Type /Pages /Kids [${kids.map((k) => `${k} 0 R`).join(' ')}] /Count ${total} >>`;
    let out = '%PDF-1.4\n';
    const offsets = [];
    objs.forEach((o, i) => {
      offsets.push(Buffer.byteLength(out, 'latin1'));
      out += `${i + 1} 0 obj\n${o}\nendobj\n`;
    });
    const xref = Buffer.byteLength(out, 'latin1');
    out += `xref\n0 ${objs.length + 1}\n0000000000 65535 f \n`;
    offsets.forEach((o) => { out += `${String(o).padStart(10, '0')} 00000 n \n`; });
    out += `trailer\n<< /Size ${objs.length + 1} /Root ${catalog} 0 R >>\nstartxref\n${xref}\n%%EOF\n`;
    return Buffer.from(out, 'latin1');
  }
}
