import React from 'react';
import { Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { CircleCheckBig, LogIn, ShieldCheck } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { Alert } from '@/components/ui/Alert';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { ResendVerificationButton } from '@/components/auth/ResendVerificationButton';
import { authService, getApiErrorMessage } from '@/services/authService';
import { verifyOtpSchema, VerifyOtpFormValues } from '@/types/authSchemas';

interface OtpVerificationFormProps {
  /** Email đã đăng ký. Bỏ trống thì hiển thị ô nhập email. */
  email?: string;
  /** Bắt đầu đếm ngược nút gửi lại (vừa đăng ký xong). */
  startWithCooldown?: boolean;
}

/** Nhập mã OTP 6 chữ số để xác thực email tài khoản bệnh nhân. */
export const OtpVerificationForm: React.FC<OtpVerificationFormProps> = ({ email, startWithCooldown = false }) => {
  const {
    register,
    handleSubmit,
    watch,
    setValue,
    formState: { errors },
  } = useForm<VerifyOtpFormValues>({
    resolver: zodResolver(verifyOtpSchema),
    defaultValues: { email: email ?? '', code: '' },
  });

  const verify = useMutation({
    mutationFn: (v: VerifyOtpFormValues) => authService.verifyEmail(v.email.trim(), v.code.trim()),
  });

  const currentEmail = watch('email')?.trim() ?? '';
  const codeField = register('code');

  if (verify.isSuccess) {
    return (
      <div className="text-center">
        <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl border border-emerald-200 bg-emerald-50 text-emerald-600">
          <CircleCheckBig className="h-8 w-8" />
        </div>
        <h2 className="mt-5 text-xl font-bold text-slate-900">Xác thực email thành công</h2>
        <p className="mt-2 text-sm text-slate-600">
          Email <strong className="text-slate-900">{verify.data.data.email}</strong> đã được xác thực. Bạn có thể đăng nhập ngay bây giờ.
        </p>
        <Link to="/login" className="mt-6 block">
          <Button className="w-full gap-2">
            <LogIn className="h-4 w-4" />
            Đăng nhập
          </Button>
        </Link>
      </div>
    );
  }

  return (
    <div className="text-left">
      {verify.isError && (
        <Alert variant="destructive" className="mb-4">
          {getApiErrorMessage(verify.error, 'Không xác thực được email. Vui lòng thử lại.')}
        </Alert>
      )}
      <form onSubmit={handleSubmit((v) => verify.mutate(v))} className="space-y-4" noValidate>
        {email ? (
          <input type="hidden" {...register('email')} />
        ) : (
          <FormField label="Email đã đăng ký" htmlFor="email" required error={errors.email?.message}>
            <input id="email" type="email" autoComplete="email" placeholder="ban@example.com" className={inputClassName(!!errors.email)} {...register('email')} />
          </FormField>
        )}
        <FormField label="Mã xác thực (OTP)" htmlFor="code" required error={errors.code?.message} hint="Mã gồm 6 chữ số, có hiệu lực trong 10 phút">
          <input
            id="code"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            placeholder="••••••"
            autoFocus
            className={`${inputClassName(!!errors.code)} text-center font-mono text-2xl tracking-[0.5em]`}
            {...codeField}
            onChange={(e) => {
              // Chỉ giữ chữ số (hỗ trợ dán mã có khoảng trắng)
              const digits = e.target.value.replace(/\D/g, '').slice(0, 6);
              e.target.value = digits;
              setValue('code', digits, { shouldValidate: digits.length === 6 });
            }}
          />
        </FormField>
        <Button type="submit" className="w-full gap-2" isLoading={verify.isPending}>
          {!verify.isPending && <ShieldCheck className="h-4 w-4" />}
          {verify.isPending ? 'Đang xác thực...' : 'Xác thực'}
        </Button>
      </form>
      {currentEmail && <ResendVerificationButton email={currentEmail} startWithCooldown={startWithCooldown} className="mt-4" />}
    </div>
  );
};

export default OtpVerificationForm;
