import React from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { UserPlus } from 'lucide-react';
import { Modal } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { receptionService } from '@/services/receptionService';
import { getApiErrorMessage } from '@/services/authService';
import { ReceptionPatient, RegisterPatientForm, registerPatientSchema } from '@/types/reception';

const EMPTY_FORM: RegisterPatientForm = {
  fullName: '',
  dateOfBirth: '',
  gender: 'MALE',
  phone: '',
  identityCardNo: '',
  email: '',
  address: '',
  emergencyContactName: '',
  emergencyContactPhone: '',
  allergies: '',
};

interface Props {
  open: boolean;
  /** Gợi ý điền sẵn từ ô tra cứu (SĐT / CCCD / họ tên). */
  initialKeyword?: string;
  onClose: () => void;
  onCreated: (patient: ReceptionPatient) => void;
}

/** Điền sẵn trường phù hợp với từ khóa vừa tra cứu nhưng không thấy kết quả. */
function prefillFromKeyword(keyword?: string): Partial<RegisterPatientForm> {
  const k = (keyword ?? '').trim();
  if (!k) return {};
  if (/^(\d{9}|\d{12})$/.test(k) && !/^0\d{9}$/.test(k)) return { identityCardNo: k };
  if (/^(0|\+84)\d{9}$/.test(k)) return { phone: k };
  if (!/\d/.test(k)) return { fullName: k };
  return {};
}

export const RegisterPatientModal: React.FC<Props> = ({ open, initialKeyword, onClose, onCreated }) => {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<RegisterPatientForm>({
    resolver: zodResolver(registerPatientSchema),
    defaultValues: EMPTY_FORM,
  });

  React.useEffect(() => {
    if (open) reset({ ...EMPTY_FORM, ...prefillFromKeyword(initialKeyword) });
  }, [open, initialKeyword, reset]);

  const mutation = useMutation({
    mutationFn: (form: RegisterPatientForm) => receptionService.registerPatient(form),
    onSuccess: (res) => {
      onCreated(res.data);
      onClose();
    },
  });

  const today = new Date().toISOString().slice(0, 10);

  return (
    <Modal
      open={open}
      onClose={() => !mutation.isPending && onClose()}
      size="lg"
      title={
        <span className="flex items-center gap-2">
          <UserPlus className="h-5 w-5 text-teal-600" /> Tạo hồ sơ bệnh nhân mới
        </span>
      }
      description="Dành cho bệnh nhân đến khám lần đầu. Thông tin hành chính dùng để tiếp nhận, lập hóa đơn và liên hệ."
      footer={
        <>
          <Button variant="outline" onClick={onClose} disabled={mutation.isPending}>
            Hủy
          </Button>
          <Button type="submit" form="register-patient-form" isLoading={mutation.isPending}>
            Lưu hồ sơ
          </Button>
        </>
      }
    >
      <form
        id="register-patient-form"
        noValidate
        onSubmit={handleSubmit((values) => mutation.mutate(values))}
        className="space-y-4"
      >
        {mutation.isError && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">
            {getApiErrorMessage(mutation.error, 'Không lưu được hồ sơ bệnh nhân. Vui lòng thử lại.')}
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div className="sm:col-span-2">
            <FormField label="Họ và tên" htmlFor="fullName" required error={errors.fullName?.message}>
              <input id="fullName" className={inputClassName(!!errors.fullName)} placeholder="VD: Nguyễn Văn An" {...register('fullName')} />
            </FormField>
          </div>
          <FormField label="Ngày sinh" htmlFor="dateOfBirth" required error={errors.dateOfBirth?.message}>
            <input id="dateOfBirth" type="date" max={today} className={inputClassName(!!errors.dateOfBirth)} {...register('dateOfBirth')} />
          </FormField>
          <FormField label="Giới tính" htmlFor="gender" required error={errors.gender?.message}>
            <select id="gender" className={inputClassName(!!errors.gender)} {...register('gender')}>
              <option value="MALE">Nam</option>
              <option value="FEMALE">Nữ</option>
              <option value="OTHER">Khác</option>
            </select>
          </FormField>
          <FormField label="Số điện thoại" htmlFor="phone" required error={errors.phone?.message}>
            <input id="phone" inputMode="tel" className={inputClassName(!!errors.phone)} placeholder="0912345678" {...register('phone')} />
          </FormField>
          <FormField label="Số CCCD / CMND" htmlFor="identityCardNo" error={errors.identityCardNo?.message} hint="12 số (CCCD) hoặc 9 số (CMND cũ)">
            <input id="identityCardNo" inputMode="numeric" className={inputClassName(!!errors.identityCardNo)} {...register('identityCardNo')} />
          </FormField>
          <FormField label="Email" htmlFor="email" error={errors.email?.message}>
            <input id="email" type="email" className={inputClassName(!!errors.email)} {...register('email')} />
          </FormField>
          <FormField label="Địa chỉ" htmlFor="address" error={errors.address?.message}>
            <input id="address" className={inputClassName(!!errors.address)} placeholder="Số nhà, phường/xã, tỉnh/thành" {...register('address')} />
          </FormField>
          <FormField label="Người liên hệ khẩn cấp" htmlFor="emergencyContactName" error={errors.emergencyContactName?.message}>
            <input id="emergencyContactName" className={inputClassName(!!errors.emergencyContactName)} {...register('emergencyContactName')} />
          </FormField>
          <FormField label="SĐT người liên hệ" htmlFor="emergencyContactPhone" error={errors.emergencyContactPhone?.message}>
            <input id="emergencyContactPhone" inputMode="tel" className={inputClassName(!!errors.emergencyContactPhone)} {...register('emergencyContactPhone')} />
          </FormField>
          <div className="sm:col-span-2">
            <FormField
              label="Dị ứng đã biết"
              htmlFor="allergies"
              error={errors.allergies?.message}
              hint="Hỏi bệnh nhân về dị ứng thuốc / thức ăn để cảnh báo bác sĩ. Để trống nếu không có."
            >
              <input id="allergies" className={inputClassName(!!errors.allergies)} placeholder="VD: Penicillin" {...register('allergies')} />
            </FormField>
          </div>
        </div>
      </form>
    </Modal>
  );
};
