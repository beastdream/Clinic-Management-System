import React from 'react';
import { Printer, Ticket } from 'lucide-react';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { PRIORITY_LABELS } from '@/types/reception';
import { escapeHtml } from '@/lib/utils';

export interface QueueTicketData {
  queueNumber: number;
  priority?: string;
  patientName?: string;
  patientCode?: string;
  roomName?: string;
  specialtyName?: string;
  doctorName?: string;
  appointmentCode?: string;
}

/** In phiếu số thứ tự trong cửa sổ riêng để không in kèm giao diện quản trị. */
function printTicket(t: QueueTicketData) {
  const win = window.open('', '_blank', 'width=380,height=560');
  if (!win) return;
  const now = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' }).format(new Date());
  const priority = t.priority && t.priority !== 'NORMAL' ? `<p class="prio">ƯU TIÊN: ${escapeHtml(PRIORITY_LABELS[t.priority] ?? t.priority)}</p>` : '';
  win.document.write(`<!doctype html><html lang="vi"><head><meta charset="utf-8"><title>Phiếu số thứ tự</title>
<style>
  body{font-family:Arial,sans-serif;text-align:center;margin:16px;color:#0f172a}
  h1{font-size:15px;margin:0}
  .sub{font-size:11px;color:#475569;margin:2px 0 10px}
  .num{font-size:72px;font-weight:800;margin:6px 0;letter-spacing:2px}
  .room{font-size:16px;font-weight:700}
  .prio{font-size:13px;font-weight:700;color:#b45309;border:1px dashed #b45309;padding:4px;margin:8px 0}
  table{width:100%;font-size:12px;margin-top:10px;text-align:left}
  td{padding:2px 0}
  .foot{font-size:10px;color:#64748b;margin-top:12px}
</style></head><body>
<h1>MEDICARE CLINIC</h1>
<p class="sub">PHIẾU SỐ THỨ TỰ KHÁM BỆNH</p>
<div class="num">${escapeHtml(String(t.queueNumber).padStart(3, '0'))}</div>
<div class="room">${escapeHtml(t.roomName ?? '')}</div>
${priority}
<table>
  <tr><td>Bệnh nhân:</td><td><b>${escapeHtml(t.patientName ?? '')}</b></td></tr>
  <tr><td>Mã BN:</td><td>${escapeHtml(t.patientCode ?? '')}</td></tr>
  <tr><td>Chuyên khoa:</td><td>${escapeHtml(t.specialtyName ?? '')}</td></tr>
  <tr><td>Bác sĩ:</td><td>${escapeHtml(t.doctorName ?? 'Theo phân công')}</td></tr>
  <tr><td>Mã lượt:</td><td>${escapeHtml(t.appointmentCode ?? '')}</td></tr>
</table>
<p class="foot">In lúc ${escapeHtml(now)} — Vui lòng chờ gọi số trước phòng khám.</p>
<script>window.onload=function(){window.print();}</script>
</body></html>`);
  win.document.close();
}

export const QueueTicketModal: React.FC<{ ticket: QueueTicketData | null; onClose: () => void }> = ({ ticket, onClose }) => {
  if (!ticket) return null;
  const isPriority = ticket.priority && ticket.priority !== 'NORMAL';
  return (
    <Modal
      open={!!ticket}
      onClose={onClose}
      title={
        <span className="flex items-center gap-2">
          <Ticket className="h-5 w-5 text-teal-600" /> Đã cấp số thứ tự
        </span>
      }
      description="Đưa phiếu cho bệnh nhân và hướng dẫn tới đúng phòng khám."
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Đóng
          </Button>
          <Button onClick={() => printTicket(ticket)} className="gap-1.5">
            <Printer className="h-4 w-4" /> In phiếu số
          </Button>
        </>
      }
    >
      <div className="text-center space-y-2 py-2">
        <div className="text-xs font-semibold uppercase tracking-wider text-slate-500">Số thứ tự</div>
        <div className="text-6xl font-black font-mono text-teal-700">{String(ticket.queueNumber).padStart(3, '0')}</div>
        <div className="text-base font-bold text-slate-900">{ticket.roomName}</div>
        {isPriority && (
          <div className="inline-block rounded-md border border-amber-300 bg-amber-50 px-2 py-1 text-xs font-bold text-amber-700">
            Ưu tiên: {PRIORITY_LABELS[ticket.priority!] ?? ticket.priority}
          </div>
        )}
        <div className="text-sm text-slate-600">
          {ticket.patientName} <span className="font-mono text-slate-400">({ticket.patientCode})</span>
        </div>
        <div className="text-xs text-slate-500">
          {ticket.specialtyName}
          {ticket.doctorName ? ` • ${ticket.doctorName}` : ''}
        </div>
      </div>
    </Modal>
  );
};
