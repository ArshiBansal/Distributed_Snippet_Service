export interface DiffLine {
  kind: "same" | "added" | "removed";
  text: string;
}

export function diffLines(before: string, after: string, maxCells = 250_000): DiffLine[] | null {
  const left = before.split("\n");
  const right = after.split("\n");
  const columns = right.length + 1;
  const cellCount = (left.length + 1) * columns;
  if (cellCount > maxCells) return null;

  const matrix = new Uint32Array(cellCount);
  for (let row = left.length - 1; row >= 0; row -= 1) {
    for (let column = right.length - 1; column >= 0; column -= 1) {
      const position = row * columns + column;
      matrix[position] = left[row] === right[column]
        ? matrix[(row + 1) * columns + column + 1] + 1
        : Math.max(matrix[(row + 1) * columns + column], matrix[position + 1]);
    }
  }

  const lines: DiffLine[] = [];
  let row = 0;
  let column = 0;
  while (row < left.length && column < right.length) {
    if (left[row] === right[column]) {
      lines.push({ kind: "same", text: left[row] });
      row += 1;
      column += 1;
    } else if (matrix[(row + 1) * columns + column] >= matrix[row * columns + column + 1]) {
      lines.push({ kind: "removed", text: left[row] });
      row += 1;
    } else {
      lines.push({ kind: "added", text: right[column] });
      column += 1;
    }
  }
  while (row < left.length) lines.push({ kind: "removed", text: left[row++] });
  while (column < right.length) lines.push({ kind: "added", text: right[column++] });
  return lines;
}

export function DiffView({
  before,
  after,
  beforeLabel,
  afterLabel,
}: {
  before: string;
  after: string;
  beforeLabel: string;
  afterLabel: string;
}) {
  const lines = diffLines(before, after);
  if (!lines) {
    return (
      <div className="diff-columns">
        <section><h3>{beforeLabel}</h3><pre>{before}</pre></section>
        <section><h3>{afterLabel}</h3><pre>{after}</pre></section>
        <p className="view-info">This comparison is too large for an inline diff; shown side by side.</p>
      </div>
    );
  }
  return (
    <section className="diff-panel" aria-label={`${beforeLabel} compared with ${afterLabel}`}>
      <div className="diff-labels"><span>{beforeLabel}</span><span>{afterLabel}</span></div>
      <pre>{lines.map((line, index) => (
        <span className={`diff-line diff-${line.kind}`} key={`${index}-${line.kind}`}>
          {line.kind === "added" ? "+" : line.kind === "removed" ? "−" : " "} {line.text}
          {"\n"}
        </span>
      ))}</pre>
    </section>
  );
}
