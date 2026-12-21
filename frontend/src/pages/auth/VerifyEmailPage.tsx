import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import { OtpVerificationForm } from '@/components/auth/OtpVerificationForm';

/** Xác thực email bằng mã OTP cho tài khoản đã đăng ký nhưng chưa xác thực (VD: mở từ trang đăng nhập). */
export const VerifyEmailPage: React.FC = () => {
  const location = useLocation();
  const email = (location.state as { email?: string } | null)?.email?.trim() || undefined;

  return (
    <div>
      <h1 className="text-2xl font-bold text-slate-900">Xác thực email</h1>
      <p className="mt-1.5 text-sm text-slate-500">
        {email ? (
          <>
            Nhập mã 6 chữ số đã gửi tới <strong className="text-slate-800">{email}</strong>. Chưa nhận được mã? Bấm "Gửi lại mã xác thực".
          </>
        ) : (
          'Nhập email đã đăng ký và mã 6 chữ số trong email. Chưa có mã? Nhập email rồi bấm "Gửi lại mã xác thực".'
        )}
      </p>

      <div className="mt-6">
        <OtpVerificationForm email={email} />
      </div>

      <div className="mt-8 border-t border-slate-200 pt-6 text-center text-sm text-slate-600">
        <Link to="/login" className="font-semibold text-teal-700 hover:text-teal-800 hover:underline">
          Quay lại đăng nhập
        </Link>
      </div>
    </div>
  );
};

export default VerifyEmailPage;
