// Kiểm thử hệ thống qua API. CHỈ chạy trên môi trường dev cục bộ: script tạo dữ liệu giả lập vào DB.
// Tài khoản bên dưới là tài khoản seed dev (xem header V2__seed_initial_data.sql, V4__seed_comprehensive_demo_data.sql).
export const BASE = process.env.API_BASE ?? 'http://localhost:8080/api/v1';

export async function call(method, path, token, body) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(BASE + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  let json = null;
  const text = await res.text();
  try { json = JSON.parse(text); } catch { json = text; }
  return { status: res.status, body: json, data: json?.data };
}

export async function login(username, password) {
  const r = await call('POST', '/auth/login', null, { username, password });
  if (r.status !== 200) throw new Error(`login ${username} -> ${r.status} ${JSON.stringify(r.body)}`);
  return r.data.accessToken ?? r.data.token;
}

export const ACCOUNTS = {
  admin: ['admin', 'Admin@123456'],
  reception: ['tieptan_mai', 'Staff@123456'],
  doctor: ['bs_minh', 'Doctor@123456'],
  cashier: ['thungan_hang', 'Staff@123456'],
  pharmacist: ['duocsi_nam', 'Staff@123456'],
  patient: ['benhnhan_an', 'Patient@123456'],
  patient2: ['benhnhan_binh', 'Patient@123456'],
};

export async function loginAll() {
  const t = {};
  for (const [k, [u, p]] of Object.entries(ACCOUNTS)) t[k] = await login(u, p);
  return t;
}
