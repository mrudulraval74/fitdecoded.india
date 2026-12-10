import { useState } from "react";

export type Series = { key: string; label: string; color: string };

/**
 * Small grouped bar chart over days. One shared y-axis (all series in the same unit), a legend for 2+ series,
 * per-bar hover tooltip, and a table view so no value depends on colour or hover alone.
 */
export function BarChart({ data, series, format = (n) => String(n), height = 200, title }: {
  data: Record<string, number | string>[]; series: Series[]; format?: (n: number) => string; height?: number; title: string;
}) {
  const [tip, setTip] = useState<{ x: number; y: number; day: string } | null>(null);
  const [table, setTable] = useState(false);
  const W = 760, H = height, padL = 52, padB = 22, padT = 8;
  const max = Math.max(1, ...data.flatMap((d) => series.map((s) => Number(d[s.key] ?? 0))));
  const nice = niceMax(max);
  const slot = (W - padL) / Math.max(1, data.length);
  const gap = 2;
  const barW = Math.max(2, (slot - 6) / series.length - gap);
  const y = (v: number) => padT + (H - padT - padB) * (1 - v / nice);
  const ticks = [0, nice / 2, nice];
  const every = Math.ceil(data.length / 8);

  return (
    <div className="chart">
      <div className="chart-head">
        <h3>{title}</h3>
        <div className="row">
          {series.length > 1 && series.map((s) => (
            <span key={s.key} className="legend"><i style={{ background: s.color }} />{s.label}</span>
          ))}
          <button className="ghost small" onClick={() => setTable(!table)}>{table ? "Chart" : "Table"}</button>
        </div>
      </div>
      {table ? (
        <div className="table-wrap" style={{ maxHeight: H + 40 }}>
          <table><thead><tr><th>Day</th>{series.map((s) => <th key={s.key} className="num">{s.label}</th>)}</tr></thead>
            <tbody>{data.map((d) => <tr key={String(d.day)}><td>{String(d.day)}</td>{series.map((s) => <td key={s.key} className="num">{format(Number(d[s.key] ?? 0))}</td>)}</tr>)}</tbody>
          </table>
        </div>
      ) : (
        <div style={{ position: "relative" }} onMouseLeave={() => setTip(null)}>
          <svg viewBox={`0 0 ${W} ${H}`} width="100%" role="img" aria-label={title}>
            {ticks.map((t) => (
              <g key={t}>
                <line x1={padL} x2={W} y1={y(t)} y2={y(t)} className="grid" />
                <text x={padL - 6} y={y(t) + 4} textAnchor="end" className="axis">{format(t)}</text>
              </g>
            ))}
            {data.map((d, i) => (
              <g key={String(d.day)}>
                {series.map((s, j) => {
                  const v = Number(d[s.key] ?? 0);
                  const x = padL + i * slot + 3 + j * (barW + gap);
                  const top = y(v), h = Math.max(0, y(0) - top);
                  return h > 0 ? <path key={s.key} d={roundedTop(x, top, barW, h, Math.min(4, barW / 2))} fill={s.color} /> : null;
                })}
                {i % every === 0 && <text x={padL + i * slot + slot / 2} y={H - 6} textAnchor="middle" className="axis">{String(d.day).slice(5)}</text>}
                <rect x={padL + i * slot} y={padT} width={slot} height={H - padT - padB} fill="transparent"
                  onMouseMove={(e) => {
                    const box = (e.currentTarget.ownerSVGElement as SVGSVGElement).getBoundingClientRect();
                    setTip({ x: e.clientX - box.left, y: e.clientY - box.top, day: String(d.day) });
                  }} />
              </g>
            ))}
          </svg>
          {tip && (() => {
            const d = data.find((r) => String(r.day) === tip.day)!;
            return (
              <div className="tooltip" style={{ left: Math.min(tip.x + 12, 560), top: tip.y + 8 }}>
                <div className="muted">{tip.day}</div>
                {series.map((s) => (
                  <div key={s.key} className="tip-row"><i style={{ background: s.color }} /><b>{format(Number(d[s.key] ?? 0))}</b> {s.label}</div>
                ))}
              </div>
            );
          })()}
        </div>
      )}
    </div>
  );
}

function niceMax(v: number) {
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  for (const m of [1, 2, 2.5, 5, 10]) if (m * p >= v) return m * p;
  return 10 * p;
}

function roundedTop(x: number, y: number, w: number, h: number, r: number) {
  r = Math.min(r, h);
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`;
}
