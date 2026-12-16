import React from 'react';
import { formatVND } from '@/lib/utils';

/**
 * Mã QR chuyển khoản GIẢ LẬP (môi trường demo, không quét để chuyển tiền thật).
 * Hình vẽ được sinh cố định từ nội dung chuyển khoản để mỗi hóa đơn có một mã khác nhau.
 */
const SIZE = 25;

function hash(text: string): number {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

function isFinder(x: number, y: number): boolean {
  const inBox = (ox: number, oy: number) => x >= ox && x < ox + 7 && y >= oy && y < oy + 7;
  return inBox(0, 0) || inBox(SIZE - 7, 0) || inBox(0, SIZE - 7);
}

function finderCell(x: number, y: number): boolean {
  const lx = x >= SIZE - 7 ? x - (SIZE - 7) : x;
  const ly = y >= SIZE - 7 ? y - (SIZE - 7) : y;
  const edge = lx === 0 || lx === 6 || ly === 0 || ly === 6;
  const core = lx >= 2 && lx <= 4 && ly >= 2 && ly <= 4;
  return edge || core;
}

export const SimulatedTransferQr: React.FC<{ invoiceCode: string; amount: number }> = ({ invoiceCode, amount }) => {
  const content = `MEDICARE ${invoiceCode}`;
  const cells = React.useMemo(() => {
    let seed = hash(`${content}|${amount}`);
    const out: boolean[][] = [];
    for (let y = 0; y < SIZE; y++) {
      const row: boolean[] = [];
      for (let x = 0; x < SIZE; x++) {
        if (isFinder(x, y)) {
          row.push(finderCell(x, y));
        } else {
          seed = Math.imul(seed ^ (seed >>> 15), 2246822507) >>> 0;
          row.push((seed & 3) === 0 || (seed & 7) === 5);
        }
      }
      out.push(row);
    }
    return out;
  }, [content, amount]);

  return (
    <div className="flex flex-col items-center gap-2 sm:flex-row sm:items-start sm:gap-4">
      <svg viewBox={`0 0 ${SIZE} ${SIZE}`} className="h-36 w-36 shrink-0 rounded border border-slate-200 bg-white p-1" role="img" aria-label="Mã QR chuyển khoản giả lập">
        {cells.flatMap((row, y) =>
          row.map((on, x) => (on ? <rect key={`${x}-${y}`} x={x} y={y} width={1} height={1} fill="#0f172a" /> : null))
        )}
      </svg>
      <dl className="grid grid-cols-[auto,1fr] gap-x-2 gap-y-0.5 text-[11px] text-slate-600">
        <dt>Ngân hàng:</dt>
        <dd className="font-semibold text-slate-800">Ngân hàng Demo (giả lập)</dd>
        <dt>Số tài khoản:</dt>
        <dd className="font-mono font-semibold text-slate-800">0000 1234 5678</dd>
        <dt>Chủ tài khoản:</dt>
        <dd className="font-semibold text-slate-800">PHONG KHAM MEDICARE</dd>
        <dt>Số tiền:</dt>
        <dd className="font-mono font-bold text-indigo-700">{formatVND(amount)}</dd>
        <dt>Nội dung CK:</dt>
        <dd className="font-mono font-bold text-slate-800">{content}</dd>
        <dd className="col-span-2 mt-1 italic text-slate-400">Môi trường demo — mã QR không dùng để chuyển tiền thật.</dd>
      </dl>
    </div>
  );
};
