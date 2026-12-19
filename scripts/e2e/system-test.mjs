import { call, loginAll, BASE } from './lib.mjs';
import { writeFileSync } from 'node:fs';

const results = [];
let seq = 0;
function check(module, name, expected, actual, pass, note = '') {
  const id = `TC-${String(++seq).padStart(2, '0')}`;
  results.push({ id, module, name, expected, actual: String(actual), pass: !!pass, note });
  console.log(`${pass ? 'PASS' : 'FAIL'} ${id} [${module}] ${name} | exp: ${expected} | got: ${actual}${note ? ' | ' + note : ''}`);
}
const msg = (r) => `${r.status} ${typeof r.body === 'object' ? (r.body?.code ?? '') + ' ' + (r.body?.message ?? '') : ''}`.trim();
const rnd = (n) => Array.from({ length: n }, () => Math.floor(Math.random() * 10)).join('');

const t = await loginAll();
const PATIENT_AN = '00000000-0000-0000-0020-000000000001';
const PATIENT_BINH_ID = (await call('GET', '/portal/profile', t.patient2)).data?.id;
const SPEC_NOI = '00000000-0000-0000-0005-000000000001';
const DOC_MINH = '00000000-0000-0000-0010-000000000001';

// ================= 3. BẢO MẬT =================
{
  let r = await call('GET', '/appointments');
  check('Bảo mật', 'Gọi API nghiệp vụ không có token', '401', msg(r), r.status === 401);
  const parts = t.cashier.split('.');
  const tampered = parts[0] + '.' + parts[1] + '.' + parts[2].slice(0, -4) + 'AAAA';
  r = await call('GET', '/appointments', tampered);
  check('Bảo mật', 'Token sai chữ ký', '401', msg(r), r.status === 401);
  // expired token: header+payload with exp in past, original signature -> must be rejected
  const payload = JSON.parse(Buffer.from(parts[1], 'base64url').toString());
  payload.exp = Math.floor(Date.now() / 1000) - 3600;
  const expired = parts[0] + '.' + Buffer.from(JSON.stringify(payload)).toString('base64url') + '.' + parts[2];
  r = await call('GET', '/appointments', expired);
  check('Bảo mật', 'Token hết hạn / bị sửa payload', '401', msg(r), r.status === 401);
  r = await call('POST', '/auth/login', null, { username: 'khong_ton_tai_' + rnd(4), password: 'Sai@12345' });
  check('Bảo mật', 'Đăng nhập sai tài khoản', '401', msg(r), r.status === 401);

  const rbac = [
    ['patient', 'GET', '/appointments', 'Bệnh nhân gọi API lịch hẹn nội bộ'],
    ['patient', 'GET', '/reception/queue', 'Bệnh nhân xem hàng chờ'],
    ['reception', 'POST', '/billing/invoices/x/pay', 'Tiếp tân thu tiền'],
    ['pharmacist', 'POST', '/billing/invoices/x/pay', 'Dược sĩ thu tiền'],
    ['cashier', 'GET', '/pharmacy/dispensing/prescriptions', 'Thu ngân vào cấp phát thuốc'],
    ['cashier', 'POST', '/clinical/prescriptions', 'Thu ngân kê đơn'],
    ['reception', 'GET', '/clinical/encounters/doctor-queue', 'Tiếp tân vào hàng chờ bác sĩ'],
    ['doctor', 'GET', '/admin/users', 'Bác sĩ vào quản trị người dùng'],
    ['pharmacist', 'GET', '/reception/patients?keyword=Tran', 'Dược sĩ tra cứu quầy tiếp đón'],
    ['doctor', 'GET', '/portal/summary', 'Bác sĩ gọi API cổng bệnh nhân'],
    ['admin', 'GET', `/clinical/encounters/patient/${PATIENT_AN}`, 'Admin đọc danh sách bệnh án'],
    ['admin', 'GET', `/clinical/emr/patients/${PATIENT_AN}`, 'Admin đọc EMR'],
    ['admin', 'GET', `/clinical/prescriptions/patient/${PATIENT_AN}/past`, 'Admin đọc đơn thuốc cũ'],
  ];
  for (const [who, m, p, name] of rbac) {
    r = await call(m, p, t[who], m === 'GET' ? undefined : (p.endsWith('/pay') ? { paymentMethod: 'CASH' } : {}));
    check('Phân quyền', name, '403', msg(r), r.status === 403);
  }
}

// ================= TIẾP ĐÓN =================
const cccd1 = '0' + rnd(11), cccd2 = '0' + rnd(11);
const newPatient = (name, cccd) => ({ fullName: name, dateOfBirth: '1990-05-20', gender: 'FEMALE', phone: '09' + rnd(8), identityCardNo: cccd, email: '', address: 'Hà Nội (dữ liệu giả lập)', allergies: '' });
let p1, p2;
{
  let r = await call('POST', '/reception/patients', t.reception, newPatient('Kiểm Thử Một', cccd1));
  p1 = r.data;
  check('Tiếp đón', 'Tạo hồ sơ bệnh nhân hợp lệ', '200/201 + mã BN', `${msg(r)} ${p1?.patientCode}`, r.status < 300 && p1?.patientCode);
  r = await call('POST', '/reception/patients', t.reception, newPatient('Kiểm Thử Trùng', cccd1));
  check('Tiếp đón', 'Tạo hồ sơ trùng CCCD', '409/400, không lưu', msg(r), r.status === 409 || r.status === 400);
  r = await call('POST', '/reception/patients', t.reception, { ...newPatient('Sai SĐT', '0' + rnd(11)), phone: '12345' });
  check('Dữ liệu', 'Tạo hồ sơ SĐT sai định dạng', '400', msg(r), r.status === 400);
  r = await call('POST', '/reception/patients', t.reception, { ...newPatient('Sinh tương lai', '0' + rnd(11)), dateOfBirth: '2099-01-01' });
  check('Dữ liệu', 'Ngày sinh ở tương lai', '400', msg(r), r.status === 400);
  const [ra, rb] = await Promise.all([
    call('POST', '/reception/patients', t.reception, newPatient('Kiểm Thử Hai', cccd2)),
    call('POST', '/reception/patients', t.reception, newPatient('Kiểm Thử Ba', '0' + rnd(11))),
  ]);
  p2 = ra.data;
  check('Đồng thời', '2 quầy tạo hồ sơ bệnh nhân mới cùng lúc', 'cả 2 thành công, mã BN khác nhau', ` ${ra.data?.patientCode} |  ${rb.data?.patientCode}`, ra.status < 300 && rb.status < 300 && ra.data?.patientCode !== rb.data?.patientCode);
  r = await call('GET', `/reception/patients?keyword=${cccd1}`, t.reception);
  const found = (r.data?.items ?? r.data ?? []).some?.((x) => x.id === p1?.id);
  check('Tiếp đón', 'Tra cứu bệnh nhân theo CCCD', 'tìm thấy', `${msg(r)} found=${found}`, found);
}

// concurrency: 2 walk-ins at once -> distinct queue numbers
let walkAn;
{
  const [a, b] = await Promise.all([
    call('POST', '/reception/walk-in', t.reception, { patientId: p1.id, specialtyId: SPEC_NOI, doctorId: DOC_MINH, reason: 'Sốt nhẹ (giả lập)', priority: 'NORMAL' }),
    call('POST', '/reception/walk-in', t.reception, { patientId: p2.id, specialtyId: SPEC_NOI, doctorId: DOC_MINH, reason: 'Ho khan (giả lập)', priority: 'ELDERLY' }),
  ]);
  const qa = a.data?.queueNumber, qb = b.data?.queueNumber;
  check('Đồng thời', '2 tiếp tân check-in cùng lúc cùng phòng', 'cả 2 thành công, STT khác nhau', `${a.status}/${b.status} STT ${qa} & ${qb}`, a.status < 300 && b.status < 300 && qa && qb && qa !== qb);
  const [c, d] = await Promise.all([
    call('POST', '/reception/walk-in', t.reception, { patientId: PATIENT_AN, specialtyId: SPEC_NOI, doctorId: DOC_MINH, reason: 'Đau đầu kéo dài (giả lập)', priority: 'NORMAL' }),
    call('POST', '/reception/walk-in', t.reception, { patientId: PATIENT_AN, specialtyId: SPEC_NOI, doctorId: DOC_MINH, reason: 'Đau đầu kéo dài (giả lập)', priority: 'NORMAL' }),
  ]);
  const ok = [c, d].filter((x) => x.status < 300);
  walkAn = ok[0]?.data;
  check('Đồng thời', 'Bấm tiếp đón 2 lần cùng lúc cho 1 bệnh nhân', 'chỉ 1 lượt được tạo', `${msg(c)} | ${msg(d)}`, ok.length === 1, ok.length === 2 ? 'tạo 2 lượt chờ trùng' : '');
  if (!walkAn) walkAn = ok[0]?.data;
  // Dồn dập: 6 bệnh nhân mới tiếp đón cùng lúc vào cùng phòng
  const burstPatients = await Promise.all(Array.from({ length: 6 }, (_, i) => call('POST', '/reception/patients', t.reception, newPatient(`Kiểm Thử Dồn ${i + 1}`, '0' + rnd(11)))));
  const burst = await Promise.all(burstPatients.map((bp) => call('POST', '/reception/walk-in', t.reception, { patientId: bp.data?.id, specialtyId: SPEC_NOI, doctorId: DOC_MINH, reason: 'Khám tổng quát (giả lập)', priority: 'NORMAL' })));
  const nums = burst.map((x) => x.data?.queueNumber).filter(Boolean);
  check('Đồng thời', '6 bệnh nhân tiếp đón cùng lúc cùng phòng', '6/6 thành công, 6 STT khác nhau', `${burst.filter((x) => x.status < 300).length}/6 thành công, STT [${nums.join(',')}] ${burst.filter((x) => x.status >= 300).map(msg).join(' ; ')}`, nums.length === 6 && new Set(nums).size === 6);
  const r = await call('POST', '/reception/walk-in', t.reception, { patientId: p1.id, specialtyId: '', priority: 'VIP' });
  check('Dữ liệu', 'Tiếp đón thiếu chuyên khoa, ưu tiên sai', '400', msg(r), r.status === 400);
  const q = await call('GET', '/reception/queue', t.reception);
  check('Tiếp đón', 'Hàng chờ hiển thị bệnh nhân vừa tiếp đón', 'có trong hàng chờ', `${msg(q)} n=${q.data?.length}`, q.data?.some((x) => x.patientId === p1.id));

  // Lịch hẹn đặt trước cho hôm nay -> 2 quầy check-in cùng lúc
  const today = new Date(Date.now() + 7 * 3600000).toISOString().slice(0, 10); // giờ VN
  const ra = await call('POST', '/reception/patients', t.reception, newPatient('Kiểm Thử Hẹn', '0' + rnd(11)));
  const hh = String(new Date().getUTCHours() + 7 > 21 ? 21 : (new Date().getUTCHours() + 7) % 24).padStart(2, '0');
  const ap = await call('POST', '/appointments', t.reception, { patientId: ra.data?.id, specialtyId: SPEC_NOI, appointmentDate: today, appointmentTime: `${hh}:${String(10 + Math.floor(Math.random() * 49)).padStart(2, '0')}`, reason: 'Hẹn trước (giả lập)', appointmentType: 'PHONE' });
  check('Tiếp đón', 'Tiếp tân đặt lịch hẹn qua điện thoại cho hôm nay', '201', `${msg(ap)} ${ap.data?.appointmentCode ?? ''}`, ap.status < 300);
  if (ap.data?.id) {
    const [c1, c2] = await Promise.all([
      call('PATCH', `/appointments/${ap.data.id}/check-in`, t.reception, { priority: 'NORMAL' }),
      call('PATCH', `/appointments/${ap.data.id}/check-in`, t.reception, { priority: 'NORMAL' }),
    ]);
    const q2 = await call('GET', '/reception/queue', t.reception);
    const entries = (q2.data ?? []).filter((x) => x.appointmentId === ap.data.id).length;
    check('Đồng thời', '2 quầy check-in cùng 1 lịch hẹn cùng lúc', 'chỉ 1 số thứ tự trong hàng chờ', `${msg(c1)} STT ${c1.data?.queueNumber} | ${msg(c2)} STT ${c2.data?.queueNumber} | số dòng chờ=${entries}`, entries === 1);
  }
}

// ================= ĐẶT LỊCH (portal) =================
let portalAppt;
{
  const tomorrow = new Date(Date.now() + 2 * 86400000).toISOString().slice(0, 10);
  let r = await call('POST', '/portal/appointments', t.patient, { specialtyId: SPEC_NOI, appointmentDate: tomorrow, appointmentTime: '09:30', reason: 'Khám sức khỏe định kỳ (giả lập)' });
  portalAppt = r.data;
  check('Đặt lịch', 'Bệnh nhân đặt lịch online', '200/201', `${msg(r)} ${portalAppt?.appointmentCode ?? ''}`, r.status < 300);
  r = await call('POST', '/portal/appointments', t.patient, { specialtyId: SPEC_NOI, appointmentDate: '2020-01-01', appointmentTime: '09:30', reason: 'Ngày quá khứ' });
  check('Dữ liệu', 'Đặt lịch ngày quá khứ', '400', msg(r), r.status === 400);
  r = await call('GET', '/appointments?size=50', t.reception);
  const items = r.data?.items ?? r.data?.content ?? r.data ?? [];
  check('Đặt lịch', 'Tiếp tân thấy lịch hẹn online', 'có lịch vừa đặt', `${msg(r)}`, JSON.stringify(items).includes(portalAppt?.id ?? '##'));
  if (portalAppt?.id) {
    r = await call('PATCH', `/portal/appointments/${portalAppt.id}/cancel`, t.patient2, { reason: 'Thử hủy lịch người khác' });
    check('Phân quyền', 'Bệnh nhân B hủy lịch của bệnh nhân A', '403/404', msg(r), r.status === 403 || r.status === 404);
    r = await call('PATCH', `/portal/appointments/${portalAppt.id}/cancel`, t.patient, { reason: 'Bận việc đột xuất' });
    check('Đặt lịch', 'Bệnh nhân hủy lịch của mình', '200', msg(r), r.status === 200);
  }
}

// ================= BÁC SĨ =================
let encId, rxId, orderId, med;
{
  let r = await call('GET', '/clinical/encounters/doctor-queue', t.doctor);
  const item = r.data?.find((x) => x.patientId === PATIENT_AN && !x.encounterId);
  check('Bác sĩ', 'Bệnh nhân vừa tiếp đón xuất hiện ở hàng chờ bác sĩ', 'có', `${msg(r)} appt=${item?.appointmentId}`, !!item);
  r = await call('POST', `/clinical/encounters/start-from-appointment/${item?.appointmentId}`, t.doctor);
  encId = r.data?.id;
  check('Bác sĩ', 'Bắt đầu lượt khám', '200 IN_PROGRESS', `${msg(r)} ${r.data?.status}`, r.status < 300 && encId);
  r = await call('PUT', `/clinical/encounters/${encId}`, t.doctor, { chiefComplaint: 'Đau đầu 3 ngày', diagnosis: 'Đau đầu do căng thẳng', icd10Code: 'G44.2', treatmentPlan: 'Nghỉ ngơi, giảm đau', temperature: 37.2, bloodPressure: '120/80', heartRate: 78, weight: 60, height: 165 });
  check('Bác sĩ', 'Ghi sinh hiệu và chẩn đoán ICD-10', '200', msg(r), r.status === 200);
  r = await call('PUT', `/clinical/encounters/${encId}`, t.doctor, { temperature: 99, heartRate: -5 });
  check('Dữ liệu', 'Sinh hiệu vô lý (nhiệt độ 99°C, mạch âm)', '400', msg(r), r.status === 400);
  const svc = (await call('GET', '/services', t.doctor)).data?.find((s) => s.serviceType !== 'EXAM');
  r = await call('POST', '/clinical/service-orders', t.doctor, { encounterId: encId, serviceId: svc?.id, priority: 'ROUTINE', notes: 'Giả lập' });
  orderId = r.data?.id;
  check('Bác sĩ', 'Chỉ định cận lâm sàng', '200', `${msg(r)} ${svc?.name} ${r.data?.price}`, r.status < 300);
  const meds = (await call('GET', '/pharmacy/medicines?size=50', t.pharmacist)).data?.items ?? [];
  med = meds.find((m) => m.code === 'THUOC_PARA_500') ?? meds.find((m) => m.usableStock > 100);
  r = await call('POST', '/clinical/prescriptions', t.doctor, { encounterId: encId, diagnosis: 'Đau đầu do căng thẳng', advice: 'Uống nhiều nước', items: [{ medicineId: med.id, quantity: 10, morningDose: '1', eveningDose: '1', usageTiming: 'Sau ăn', usageRoute: 'Uống', daysCount: 5 }] });
  rxId = r.data?.id;
  check('Bác sĩ', 'Kê đơn thuốc', '200', `${msg(r)} ${r.data?.prescriptionCode}`, r.status < 300 && rxId);
  r = await call('POST', '/clinical/prescriptions', t.doctor, { encounterId: encId, items: [{ medicineId: med.id, quantity: 0 }] });
  check('Dữ liệu', 'Kê đơn số lượng 0', '400', msg(r), r.status === 400);
  r = await call('POST', `/clinical/encounters/${encId}/complete`, t.doctor);
  check('Bác sĩ', 'Hoàn thành lượt khám', '200 COMPLETED', `${msg(r)} ${r.data?.status}`, r.status === 200);
  r = await call('PUT', `/clinical/encounters/${encId}`, t.doctor, { diagnosis: 'Sửa sau khi khóa' });
  check('Bác sĩ', 'Sửa bệnh án sau khi đã hoàn thành', '400/409, bị chặn', msg(r), r.status >= 400);
  r = await call('GET', `/clinical/encounters/${encId}`, t.admin);
  check('Phân quyền', 'Admin đọc chi tiết bệnh án', '403', msg(r), r.status === 403);
}

// ================= DƯỢC: chặn trước thanh toán =================
{
  let r = await call('GET', `/pharmacy/dispensing/prescriptions/${rxId}`, t.pharmacist);
  check('Dược', 'Đơn chưa thanh toán: không được cấp phát', 'canDispense=false', `${msg(r)} canDispense=${r.data?.canDispense} (${r.data?.blockingReason})`, r.data && r.data.canDispense === false);
  r = await call('POST', `/pharmacy/dispensing/prescriptions/${rxId}/dispense`, t.pharmacist, { confirmAllergyWarning: true });
  check('Dược', 'Gọi cấp phát khi chưa thanh toán', 'bị từ chối 4xx', msg(r), r.status >= 400 && r.status < 500);
}

// ================= THU NGÂN =================
let invId, invTotal;
{
  let r = await call('GET', '/billing/invoices/billable-encounters', t.cashier);
  check('Thu ngân', 'Lượt khám xuất hiện trong danh sách chờ lập hóa đơn', 'có', msg(r), JSON.stringify(r.data ?? '').includes(encId));
  const [a, b] = await Promise.all([
    call('POST', `/billing/invoices/from-encounter/${encId}`, t.cashier),
    call('POST', `/billing/invoices/from-encounter/${encId}`, t.cashier),
  ]);
  const ok = [a, b].filter((x) => x.status < 300);
  const inv = ok[0]?.data;
  invId = inv?.id; invTotal = inv?.totalAmount;
  const ids = new Set(ok.map((x) => x.data?.id));
  const active = (await call('GET', `/billing/invoices/encounter/${encId}/payment-status`, t.cashier)).data?.invoices ?? [];
  check('Đồng thời', 'Lập hóa đơn từ lượt khám 2 lần cùng lúc', 'chỉ 1 hóa đơn (2 lần bấm trả cùng hóa đơn)', `${msg(a)} ${a.data?.invoiceCode ?? ''} | ${msg(b)} ${b.data?.invoiceCode ?? ''} | số HĐ của lượt khám=${active.length}`, ids.size === 1 && active.length === 1);
  const sumItems = (inv?.items ?? []).reduce((s, i) => s + Number(i.amount ?? i.totalPrice ?? i.lineTotal ?? (i.unitPrice * i.quantity)), 0);
  check('Thu ngân', 'Tổng tiền = tổng các dòng (phí khám + CLS)', `${sumItems}`, `${invTotal} (${(inv?.items ?? []).map((i) => i.serviceName ?? i.description).join(', ')})`, Number(invTotal) === sumItems && sumItems > 0);
  r = await call('POST', `/billing/invoices/${invId}/pay`, t.cashier, { paymentMethod: 'BITCOIN' });
  check('Dữ liệu', 'Phương thức thanh toán không hợp lệ', '400', msg(r), r.status === 400);
  const [p, q] = await Promise.all([
    call('POST', `/billing/invoices/${invId}/pay`, t.cashier, { paymentMethod: 'BANK_TRANSFER', transactionReference: 'QR' + rnd(6) }),
    call('POST', `/billing/invoices/${invId}/pay`, t.cashier, { paymentMethod: 'CASH' }),
  ]);
  check('Đồng thời', 'Thanh toán 1 hóa đơn 2 lần cùng lúc', '1 thành công, 1 bị chặn', `${msg(p)} | ${msg(q)}`, [p, q].filter((x) => x.status < 300).length === 1);
  r = await call('POST', `/billing/invoices/${invId}/pay`, t.cashier, { paymentMethod: 'CASH' });
  check('Thu ngân', 'Thanh toán lại hóa đơn đã thu', 'bị chặn 4xx', msg(r), r.status >= 400);
  r = await call('GET', `/billing/invoices/${invId}`, t.cashier);
  check('Thu ngân', 'Hóa đơn chuyển PAID, có dữ liệu phiếu thu', 'PAID', `${msg(r)} ${r.data?.status}`, r.data?.status === 'PAID');
  r = await call('GET', `/billing/invoices/encounter/${encId}/payment-status`, t.pharmacist);
  check('Thu ngân', 'Trạng thái thanh toán lượt khám', 'fullyPaid=true', `${msg(r)} fullyPaid=${r.data?.fullyPaid}`, r.data?.fullyPaid === true);

  // manual invoice -> cancel -> pay
  const svc = (await call('GET', '/billing/invoices/services', t.cashier)).data[0];
  r = await call('POST', '/billing/invoices', t.cashier, { patientId: p2.id, items: [{ serviceId: svc.id, quantity: 2 }] });
  const inv2 = r.data;
  check('Thu ngân', 'Tạo hóa đơn thủ công (2 x dịch vụ)', `${svc.price * 2}`, `${msg(r)} total=${inv2?.totalAmount}`, Number(inv2?.totalAmount) === svc.price * 2);
  r = await call('POST', '/billing/invoices', t.cashier, { patientId: p2.id, items: [{ serviceId: svc.id, quantity: 0 }] });
  check('Dữ liệu', 'Hóa đơn số lượng 0', '400', msg(r), r.status === 400);
  r = await call('POST', `/billing/invoices/${inv2.id}/cancel`, t.cashier, {});
  check('Dữ liệu', 'Hủy hóa đơn không ghi lý do', '400', msg(r), r.status === 400);
  r = await call('POST', `/billing/invoices/${inv2.id}/cancel`, t.cashier, { cancellationReason: 'Nhập nhầm dịch vụ' });
  check('Thu ngân', 'Hủy hóa đơn có lý do', '200 CANCELLED', `${msg(r)} ${r.data?.status}`, r.status === 200);
  r = await call('POST', `/billing/invoices/${inv2.id}/pay`, t.cashier, { paymentMethod: 'CASH' });
  check('Thu ngân', 'Thanh toán hóa đơn đã hủy', 'bị chặn 4xx', msg(r), r.status >= 400 && r.status < 500);
  r = await call('POST', `/billing/invoices/${invId}/cancel`, t.cashier, { cancellationReason: 'Thử hủy hóa đơn đã thu' });
  check('Thu ngân', 'Hủy hóa đơn đã thanh toán', 'bị chặn (cần hoàn tiền)', msg(r), r.status >= 400);
}

// ================= DƯỢC: cấp phát FEFO =================
{
  const stockOf = async () => ((await call('GET', '/pharmacy/medicines?size=100', t.pharmacist)).data?.items ?? []).find((m) => m.id === med.id);
  const before = await stockOf();
  const batchesBefore = ((await call('GET', `/pharmacy/batches?medicineId=${med.id}&size=50`, t.pharmacist)).data?.items ?? []).filter((b) => b.medicineId === med.id);
  let r = await call('GET', `/pharmacy/dispensing/prescriptions/${rxId}`, t.pharmacist);
  check('Dược', 'Sau thanh toán: được phép cấp phát', 'canDispense=true', `${msg(r)} canDispense=${r.data?.canDispense} ${r.data?.blockingReason ?? ''}`, r.data?.canDispense === true);
  const alloc = r.data?.lines?.[0]?.allocations ?? [];
  const usable = batchesBefore.filter((b) => b.currentQuantity > 0 && b.status === 'ACTIVE' && b.expiryState !== 'EXPIRED').sort((x, y) => x.expiryDate.localeCompare(y.expiryDate));
  const firstAlloc = alloc[0]?.batchCode ?? alloc[0]?.batchId;
  check('Dược', 'Phân bổ lô theo FEFO (lô hết hạn sớm nhất trước)', usable[0]?.batchCode, JSON.stringify(alloc.map((a) => `${a.batchCode}:${a.quantity}:${a.expiryDate}`)), firstAlloc === usable[0]?.batchCode || firstAlloc === usable[0]?.id);
  const [a, b] = await Promise.all([
    call('POST', `/pharmacy/dispensing/prescriptions/${rxId}/dispense`, t.pharmacist, { confirmAllergyWarning: true, notes: 'Kiểm thử' }),
    call('POST', `/pharmacy/dispensing/prescriptions/${rxId}/dispense`, t.pharmacist, { confirmAllergyWarning: true, notes: 'Kiểm thử' }),
  ]);
  check('Đồng thời', '2 dược sĩ cấp phát cùng 1 đơn cùng lúc', '1 thành công, 1 bị chặn', `${msg(a)} | ${msg(b)}`, [a, b].filter((x) => x.status < 300).length === 1);
  const after = await stockOf();
  check('Dữ liệu', 'Tồn kho giảm đúng số lượng cấp phát (10)', `${before.totalStock} -> ${before.totalStock - 10}`, `${before.totalStock} -> ${after.totalStock}`, after.totalStock === before.totalStock - 10);
  r = await call('GET', `/pharmacy/inventory/transactions?medicineId=${med.id}&size=5`, t.pharmacist);
  check('Dữ liệu', 'Có giao dịch xuất kho ghi lại lô', 'có giao dịch', `${msg(r)} n=${(r.data?.items ?? r.data ?? []).length}`, (r.data?.items ?? r.data ?? []).length > 0);
  r = await call('POST', '/pharmacy/inventory/adjustments', t.pharmacist, { batchId: usable[0]?.id, quantityChange: -99999999, reason: 'Thử âm kho' });
  check('Dữ liệu', 'Điều chỉnh kho làm tồn âm', '400', msg(r), r.status === 400);
}

// ================= CỔNG BỆNH NHÂN =================
{
  let r = await call('GET', '/portal/encounters', t.patient);
  check('Cổng BN', 'Bệnh nhân thấy lượt khám của mình', 'có', msg(r), JSON.stringify(r.data ?? '').includes(encId));
  r = await call('GET', '/portal/prescriptions', t.patient);
  check('Cổng BN', 'Bệnh nhân thấy đơn thuốc của mình', 'có', msg(r), JSON.stringify(r.data ?? '').includes(rxId));
  r = await call('GET', '/portal/invoices', t.patient);
  check('Cổng BN', 'Bệnh nhân thấy hóa đơn của mình', 'có', msg(r), JSON.stringify(r.data ?? '').includes(invId));
  r = await call('GET', `/portal/encounters/${encId}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B xem lượt khám của A qua portal', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/portal/invoices/${invId}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B xem hóa đơn của A qua portal', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/clinical/encounters/${encId}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B đọc bệnh án A qua /clinical/encounters/{id}', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/clinical/encounters/patient/${PATIENT_AN}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B liệt kê bệnh án A qua /clinical/encounters/patient/{id}', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/clinical/encounters`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B gọi /clinical/encounters (danh sách chung)', 'chỉ thấy của mình', `${msg(r)} lộ A=${JSON.stringify(r.data ?? '').includes(PATIENT_AN)}`, r.status >= 400 || !JSON.stringify(r.data ?? '').includes(PATIENT_AN));
  r = await call('GET', `/patients/${PATIENT_AN}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B xem hồ sơ hành chính A qua /patients/{id}', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/billing/invoices/${invId}`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B xem hóa đơn A qua /billing/invoices/{id}', '403/404', msg(r), r.status === 403 || r.status === 404);
  r = await call('GET', `/billing/invoices?size=50`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B liệt kê hóa đơn qua /billing/invoices', 'chỉ thấy của mình', `${msg(r)} lộ A=${JSON.stringify(r.data ?? '').includes(invId)}`, r.status >= 400 || !JSON.stringify(r.data ?? '').includes(invId));
  r = await call('GET', `/portal/encounters/${encId}/service-orders`, t.patient2);
  check('Phân quyền', 'Bệnh nhân B xem kết quả CLS của A', '403/404', msg(r), r.status === 403 || r.status === 404);
}

// ================= ADMIN =================
{
  let r = await call('GET', '/admin/audit-logs?size=20', t.admin);
  const s = JSON.stringify(r.data ?? '');
  check('Admin', 'Nhật ký kiểm toán có ghi thao tác nghiệp vụ', 'có các action', `${msg(r)}`, r.status === 200 && s.length > 50, s.match(/"action":"[A-Z_]+"/g)?.slice(0, 8).join(' '));
  r = await call('GET', '/admin/reports/summary', t.admin);
  check('Admin', 'Báo cáo tổng hợp', '200', msg(r), r.status === 200);
}

writeFileSync(new URL('./results.json', import.meta.url), JSON.stringify({ encId, rxId, invId, results }, null, 2));
const fail = results.filter((r) => !r.pass);
console.log(`\nTOTAL ${results.length} PASS ${results.length - fail.length} FAIL ${fail.length}`);
