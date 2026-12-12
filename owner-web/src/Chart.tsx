import { useEffect, useRef, useState } from "react";

export type Series = { key: string; label: string; color: string };

/**
 * Grouped bar chart over days. One shared y-axis (all series in the same unit), a legend for 2+ series,
 * per-day hover tooltip, and a table view so no value depends on colour or hover alone.
 * Drawn at the box's real pixel width, so axis text stays the same size in narrow and wide cards.
 */
export function BarChart({ data, series, format = (n) => String(n), height = 220, title, total }: {
  data: Record<string, number | string>[]; series: Series[]; format?: (n: number) => string; height?: number; title: string;
  /** Optional line under the title, e.g. the period total. */
  total?: string;
}) {
  const [tip, setTip] = useState<{ x: number; y: number; i: number } | null>(null);
  const [table, setTable] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const [W, setW] = useState(700);
  useEffect(() => {
    const el = box.current;
    if (!el) return;
    const ro = new ResizeObserver(([e]) => setW(Math.max(240, Math.round(e.contentRect.width))));
    ro.observe(el);
    return () => ro.disconnect();
  }, [table]);

  const H = height, padB = 24, padT = 10;
  const max = Math.max(0, ...data.flatMap((d) => series.map((s) => Number(d[s.key] ?? 0))));
  const nice = niceMax(Math.max(max, 1e-9));
  const padL = Math.max(34, format(nice).length * 7 + 12);
  const slot = (W - padL) / Math.max(1, data.length);
  const gap = 2;
  const barW = Math.max(2, Math.min(22, (slot * 0.7) / series.length - gap));
  const groupW = series.length * barW + (series.length - 1) * gap;
  const y = (v: number) => padT + (H - padT - padB) * (1 - v / nice);
  const ticks = [0, nice / 2, nice];
  const labelEvery = Math.max(1, Math.ceil(data.length / Math.max(2, Math.floor((W - padL) / 64))));
  const empty = max === 0;

  return (
    <div className="chart">
      <div className="chart-head">
        <div>
          <h3>{title}</h3>
          {total && <div className="chart-total">{total}</div>}
        </div>
        <div className="row">
          {series.length > 1 && series.map((s) => (
            <span key={s.key} className="legend"><i style={{ background: s.color }} />{s.label}</span>
          ))}
          <button className="ghost small" onClick={() => setTable(!table)}>{table ? "Chart" : "Table"}</button>
        </div>
      </div>
      {table ? (
        <div className="table-wrap" style={{ maxHeight: H + 40, boxShadow: "none" }}>
          <table><thead><tr><th>Day</th>{series.map((s) => <th key={s.key} className="num">{s.label}</th>)}</tr></thead>
            <tbody>{data.map((d) => <tr key={String(d.day)}><td>{String(d.day)}</td>{series.map((s) => <td key={s.key} className="num">{format(Number(d[s.key] ?? 0))}</td>)}</tr>)}</tbody>
          </table>
        </div>
      ) : (
        <div ref={box} style={{ position: "relative" }} onMouseLeave={() => setTip(null)}>
          {empty ? <div className="empty-chart" style={{ height: H }}>No activity in this period yet</div> : (
            <svg width={W} height={H} viewBox={`0 0 ${W} ${H}`} role="img" aria-label={title} style={{ display: "block" }}>
              {ticks.map((t) => (
                <g key={t}>
                  <line x1={padL} x2={W} y1={y(t)} y2={y(t)} className="grid" />
                  <text x={padL - 8} y={y(t) + 4} textAnchor="end" className="axis">{format(t)}</text>
                </g>
              ))}
              {data.map((d, i) => (
                <g key={String(d.day)}>
                  {tip?.i === i && <rect x={padL + i * slot} y={padT} width={slot} height={H - padT - padB} className="hover-col" rx={4} />}
                  {series.map((s, j) => {
                    const v = Number(d[s.key] ?? 0);
                    const x = padL + i * slot + (slot - groupW) / 2 + j * (barW + gap);
                    const top = y(v), h = Math.max(0, y(0) - top);
                    return h > 0 ? <path key={s.key} d={roundedTop(x, top, barW, Math.max(h, 2), Math.min(4, barW / 2))} fill={s.color} /> : null;
                  })}
                  {i % labelEvery === 0 && <text x={Math.min(padL + i * slot + slot / 2, W - 22)} y={H - 6} textAnchor="middle" className="axis">{shortDay(String(d.day))}</text>}
                  <rect x={padL + i * slot} y={0} width={slot} height={H} fill="transparent"
                    onMouseMove={(e) => {
                      const r = (e.currentTarget.ownerSVGElement as SVGSVGElement).getBoundingClientRect();
                      setTip({ x: e.clientX - r.left, y: e.clientY - r.top, i });
                    }} />
                </g>
              ))}
            </svg>
          )}
          {tip && !empty && (() => {
            const d = data[tip.i];
            const left = tip.x > W - 180 ? tip.x - 170 : tip.x + 14;
            return (
              <div className="tooltip" style={{ left, top: Math.min(tip.y + 10, H - 70) }}>
                <div className="muted">{longDay(String(d.day))}</div>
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

const shortDay = (iso: string) => {
  const d = new Date(iso + "T00:00:00");
  return isNaN(d.getTime()) ? iso : d.toLocaleDateString("en-IN", { day: "numeric", month: "short" });
};
const longDay = (iso: string) => {
  const d = new Date(iso + "T00:00:00");
  return isNaN(d.getTime()) ? iso : d.toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short", year: "numeric" });
};

function niceMax(v: number) {
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  for (const m of [1, 2, 2.5, 5, 10]) if (m * p >= v) return m * p;
  return 10 * p;
}

function roundedTop(x: number, y: number, w: number, h: number, r: number) {
  r = Math.min(r, h);
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`;
}
