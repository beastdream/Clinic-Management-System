import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { UserRound } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { getApiErrorMessage } from '@/services/authService';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Alert } from '@/components/ui/Alert';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { ErrorState, LoadingRows, PageTitle } from '@/components/feedback/PageStates';
import { formatDate } from '@/lib/utils';
import { GENDER_LABELS, ProfileUpdateValues, profileUpdateSchema } from '@/types/portal';

export const PortalProfilePage: React.FC = () => {
  const queryClient = useQueryClient();
  const [saved, setSaved] = useState<string | null>(null);
  const query = useQuery({ queryKey: ['portal', 'profile'], queryFn: portalService.getProfile });
  const profile = query.data?.data;

  const {
    register,
    reset,
    handleSubmit,
    formState: { errors, isDirty },
  } = useForm<ProfileUpdateValues>({ resolver: zodResolver(profileUpdateSchema) });

  useEffect(() => {
    if (profile) {
      reset({
        phone: profile.phone ?? '',
        email: profile.email ?? '',
        address: profile.address ?? '',
        emergencyContactName: profile.emergencyContactName ?? '',
        emergencyContactPhone: profile.emergencyContactPhone ?? '',
      });
    }
  }, [profile, reset]);

  const mutation = useMutation({
    mutationFn: (v: ProfileUpdateValues) =>
      portalService.updateProfile({
        phone: v.phone,
        email: v.email || undefined,
        address: v.address || undefined,
        emergencyContactName: v.emergencyContactName || undefined,
        emergencyContactPhone: v.emergencyContactPhone || undefined,
      }),
    onSuccess: (res) => {
      setSaved(res.message);
      queryClient.invalidateQueries({ queryKey: ['portal'] });
    },
  });

  return (
    <div className="space-y-5">
      <PageTitle icon={UserRound} title="Hồ sơ cá nhân" description="Thông tin hành chính và liên lạc của bạn tại phòng khám." />
      {query.isLoading ? (
        <Card>
          <LoadingRows />
        </Card>
      ) : query.isError ? (
        <Card>
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        </Card>
      ) : profile ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Thông tin hành chính</CardTitle>
            </CardHeader>
            <CardContent className="space-y-2 text-sm">
              <Row label="Mã bệnh nhân" value={profile.patientCode} />
              <Row label="Họ và tên" value={profile.fullName} />
              <Row label="Ngày sinh" value={formatDate(profile.dateOfBirth)} />
              <Row label="Giới tính" value={GENDER_LABELS[profile.gender] ?? profile.gender} />
              <Row label="Số CCCD" value={profile.identityCardNo ?? '—'} />
              <Row label="Nhóm máu" value={profile.bloodType ?? '—'} />
              <Row label="Dị ứng" value={profile.allergies ?? 'Chưa ghi nhận'} />
              <p className="pt-2 text-xs text-slate-400">
                Cần sửa họ tên, ngày sinh hoặc CCCD? Vui lòng mang giấy tờ tùy thân đến quầy tiếp đón.
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle className="text-base">Thông tin liên lạc</CardTitle>
            </CardHeader>
            <CardContent>
              <form className="space-y-4" onSubmit={handleSubmit((v) => mutation.mutate(v))}>
                {saved && <Alert variant="success">{saved}</Alert>}
                {mutation.isError && <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không cập nhật được thông tin.')}</Alert>}
                <FormField label="Số điện thoại" htmlFor="phone" required error={errors.phone?.message}>
                  <input id="phone" {...register('phone')} className={inputClassName(!!errors.phone)} />
                </FormField>
                <FormField label="Email" htmlFor="email" error={errors.email?.message}>
                  <input id="email" type="email" {...register('email')} className={inputClassName(!!errors.email)} />
                </FormField>
                <FormField label="Địa chỉ" htmlFor="address" error={errors.address?.message}>
                  <input id="address" {...register('address')} className={inputClassName(!!errors.address)} />
                </FormField>
                <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                  <FormField label="Người liên hệ khẩn cấp" htmlFor="emergencyContactName" error={errors.emergencyContactName?.message}>
                    <input id="emergencyContactName" {...register('emergencyContactName')} className={inputClassName(!!errors.emergencyContactName)} />
                  </FormField>
                  <FormField label="SĐT người liên hệ" htmlFor="emergencyContactPhone" error={errors.emergencyContactPhone?.message}>
                    <input id="emergencyContactPhone" {...register('emergencyContactPhone')} className={inputClassName(!!errors.emergencyContactPhone)} />
                  </FormField>
                </div>
                <div className="flex justify-end">
                  <Button type="submit" disabled={!isDirty} isLoading={mutation.isPending}>
                    Lưu thay đổi
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>
        </div>
      ) : null}
    </div>
  );
};

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex justify-between gap-4 border-b border-slate-100 pb-2 last:border-0">
      <span className="text-slate-500">{label}</span>
      <span className="text-right font-semibold text-slate-800">{value}</span>
    </div>
  );
}
