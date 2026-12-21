import React from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { MailOpen } from 'lucide-react';
import { OtpVerificationForm } from '@/components/auth/OtpVerificationForm';

/** Hiển thị sau khi đăng ký: nhập mã OTP đã gửi tới email để kích hoạt tài khoản. */
export const CheckEmailPage: React.FC = () => {
  const location = useLocation();
  const email = (location.state as { email?: string } | null)?.email;

  if (!email) {
    return <Navigate to="/verify-email" replace />;
  }

  return (
    <div className="text-center">
      <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl border border-teal-200 bg-teal-50 text-teal-700">
        <MailOpen className="h-8 w-8" />
      </div>
      <h1 className="mt-5 text-2xl font-bold text-slate-900">Nhập mã xác thực</h1>
      <p className="mt-3 text-sm leading-relaxed text-slate-600">
        Chúng tôi đã gửi mã xác thực gồm 6 chữ số tới
        <br />
        <strong className="text-slate-900">{email}</strong>
      </p>

      <div className="mt-6">
        <OtpVerificationForm email={email} startWithCooldown />
      </div>

      <div className="mt-6 rounded-lg border border-slate-200 bg-slate-50 p-4 text-left text-xs text-slate-600">
        <p className="font-semibold text-slate-700">Không thấy email?</p>
        <ul className="mt-1.5 list-disc space-y-1 pl-4">
          <li>Kiểm tra thư mục Spam hoặc Quảng cáo.</li>
          <li>Đợi 1-2 phút rồi bấm "Gửi lại mã xác thực". Mã cũ sẽ không còn dùng được.</li>
          <li>Nhập sai 5 lần, mã bị khóa và bạn cần yêu cầu mã mới.</li>
          <li>Nếu nhập sai email, hãy đăng ký lại với email đúng.</li>
        </ul>
      </div>

      <div className="mt-8 border-t border-slate-200 pt-6 text-sm text-slate-600">
        Đã xác thực xong?{' '}
        <Link to="/login" className="font-semibold text-teal-700 hover:text-teal-800 hover:underline">
          Đăng nhập
        </Link>
      </div>
    </div>
  );
};

export default CheckEmailPage;
