/**
 * Gửi email của MediCare Clinic bằng Gmail của người cài script này (Google Apps Script).
 * Dùng khi máy chủ bị chặn cổng SMTP, ví dụ gói miễn phí của Render. Cách cài: docs/DEPLOY.md, mục "Gửi email".
 * Script chỉ xin quyền gửi thư, không đọc được hộp thư.
 */
const SECRET = 'THAY_BANG_CHUOI_BI_MAT'; // từ 32 ký tự, giống MAIL_HTTP_SECRET trên máy chủ

function doPost(e) {
  try {
    const mail = JSON.parse(e.postData.contents);
    if (SECRET.length < 32 || mail.secret !== SECRET) return reply({ ok: false, error: 'Sai mã bí mật' });
    MailApp.sendEmail({
      to: mail.to,
      subject: mail.subject,
      body: mail.text || '',
      htmlBody: mail.html || undefined,
      name: mail.name || 'MediCare Clinic',
    });
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: String((err && err.message) || err) });
  }
}

function reply(result) {
  return ContentService.createTextOutput(JSON.stringify(result)).setMimeType(ContentService.MimeType.JSON);
}
