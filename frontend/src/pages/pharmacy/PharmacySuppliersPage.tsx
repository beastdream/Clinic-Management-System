import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, Pencil, Plus, Power, Search } from 'lucide-react';
import { pharmacyService, pageItems } from '@/services/pharmacyService';
import { getApiErrorMessage } from '@/services/authService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { Supplier, SupplierFormValues, supplierSchema } from '@/types/pharmacy';
import { useIsPharmacist } from './usePharmacyRole';

export const PharmacySuppliersPage: React.FC = () => {
  const queryClient = useQueryClient();
  const canWrite = useIsPharmacist();
  const [search, setSearch] = useState('');
  const [debounced, setDebounced] = useState('');
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<Supplier | 'new' | null>(null);
  const [message, setMessage] = useState<{ type: 'success' | 'destructive'; text: string } | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebounced(search.trim());
      setPage(0);
    }, 350);
    return () => clearTimeout(t);
  }, [search]);

  const params = { search: debounced, page, size: 15 };
  const query = useQuery({
    queryKey: ['pharmacy', 'suppliers', params],
    queryFn: () => pharmacyService.getSuppliers(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const suppliers = pageItems(pageData);

  const toggleMutation = useMutation({
    mutationFn: (s: Supplier) => pharmacyService.setSupplierActive(s.id, !s.active),
    onSuccess: (res) => {
      setMessage({ type: 'success', text: res.message });
      queryClient.invalidateQueries({ queryKey: ['pharmacy', 'suppliers'] });
    },
    onError: (err) => setMessage({ type: 'destructive', text: getApiErrorMessage(err, 'Không cập nhật được trạng thái.') }),
  });

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Building2}
        title="Nhà cung cấp dược phẩm"
        description="Đối tác cung ứng thuốc. Nhà cung cấp ngừng hợp tác vẫn được giữ lại để truy xuất nguồn gốc các lô đã nhập."
        actions={
          canWrite && (
            <Button className="gap-2" onClick={() => setEditing('new')}>
              <Plus className="h-4 w-4" /> Thêm nhà cung cấp
            </Button>
          )
        }
      />

      {message && (
        <Alert variant={message.type} onClick={() => setMessage(null)} className="cursor-pointer">
          {message.text}
        </Alert>
      )}

      <Card>
        <div className="border-b border-slate-100 p-4">
          <div className="relative">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo mã, tên, mã số thuế hoặc số điện thoại..."
              className={`${inputClassName()} pl-9`}
            />
          </div>
        </div>

        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : suppliers.length === 0 ? (
          <EmptyState title="Chưa có nhà cung cấp phù hợp" />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Nhà cung cấp</th>
                  <th className="px-4 py-3">Mã số thuế</th>
                  <th className="px-4 py-3">Liên hệ</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {suppliers.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-50/60">
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-800">{s.name}</div>
                      <div className="text-xs text-slate-500">
                        {s.code}
                        {s.address ? ` · ${s.address}` : ''}
                      </div>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{s.taxCode ?? '—'}</td>
                    <td className="px-4 py-3 text-xs">
                      <div>{s.contactPerson ?? '—'}</div>
                      <div className="text-slate-500">{[s.phone, s.email].filter(Boolean).join(' · ')}</div>
                    </td>
                    <td className="px-4 py-3">
                      {s.active ? <Badge variant="success">Đang hợp tác</Badge> : <Badge variant="secondary">Ngừng hợp tác</Badge>}
                    </td>
                    <td className="px-4 py-3">
                      {canWrite && (
                        <div className="flex justify-end gap-1">
                          <Button size="icon" variant="ghost" title="Sửa" onClick={() => setEditing(s)}>
                            <Pencil className="h-4 w-4" />
                          </Button>
                          <Button
                            size="icon"
                            variant="ghost"
                            title={s.active ? 'Ngừng hợp tác' : 'Mở lại hợp tác'}
                            onClick={() => {
                              if (window.confirm(s.active ? `Ngừng hợp tác với "${s.name}"?` : `Mở lại hợp tác với "${s.name}"?`)) {
                                toggleMutation.mutate(s);
                              }
                            }}
                          >
                            <Power className={s.active ? 'h-4 w-4 text-rose-500' : 'h-4 w-4 text-emerald-600'} />
                          </Button>
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {pageData && (
          <Pagination page={page} totalPages={pageData.totalPages} totalElements={pageData.totalElements} onChange={setPage} />
        )}
      </Card>

      {editing && (
        <SupplierFormModal
          supplier={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={(text) => {
            setEditing(null);
            setMessage({ type: 'success', text });
            queryClient.invalidateQueries({ queryKey: ['pharmacy', 'suppliers'] });
          }}
        />
      )}
    </div>
  );
};

function SupplierFormModal({ supplier, onClose, onSaved }: {
  supplier: Supplier | null;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<SupplierFormValues>({
    resolver: zodResolver(supplierSchema),
    defaultValues: {
      code: supplier?.code ?? '',
      name: supplier?.name ?? '',
      taxCode: supplier?.taxCode ?? '',
      phone: supplier?.phone ?? '',
      email: supplier?.email ?? '',
      address: supplier?.address ?? '',
      contactPerson: supplier?.contactPerson ?? '',
    },
  });

  const mutation = useMutation({
    mutationFn: (values: SupplierFormValues) => {
      const payload = {
        code: values.code,
        name: values.name,
        taxCode: values.taxCode || undefined,
        phone: values.phone || undefined,
        email: values.email || undefined,
        address: values.address || undefined,
        contactPerson: values.contactPerson || undefined,
      };
      return supplier ? pharmacyService.updateSupplier(supplier.id, payload) : pharmacyService.createSupplier(payload);
    },
    onSuccess: (res) => onSaved(res.message),
  });

  const submit = handleSubmit((v) => mutation.mutate(v));

  return (
    <Modal
      open
      onClose={onClose}
      title={supplier ? `Sửa nhà cung cấp ${supplier.code}` : 'Thêm nhà cung cấp'}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Hủy
          </Button>
          <Button isLoading={mutation.isPending} onClick={submit}>
            Lưu
          </Button>
        </>
      }
    >
      <form className="grid grid-cols-1 gap-4 sm:grid-cols-2" onSubmit={submit}>
        {mutation.isError && (
          <div className="sm:col-span-2">
            <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không lưu được nhà cung cấp.')}</Alert>
          </div>
        )}
        <FormField label="Mã nhà cung cấp" htmlFor="code" required error={errors.code?.message}>
          <input id="code" {...register('code')} className={inputClassName(!!errors.code)} placeholder="VD: NCC-004" />
        </FormField>
        <FormField label="Mã số thuế" htmlFor="taxCode" error={errors.taxCode?.message}>
          <input id="taxCode" {...register('taxCode')} className={inputClassName(!!errors.taxCode)} />
        </FormField>
        <div className="sm:col-span-2">
          <FormField label="Tên nhà cung cấp" htmlFor="name" required error={errors.name?.message}>
            <input id="name" {...register('name')} className={inputClassName(!!errors.name)} />
          </FormField>
        </div>
        <FormField label="Người liên hệ" htmlFor="contactPerson" error={errors.contactPerson?.message}>
          <input id="contactPerson" {...register('contactPerson')} className={inputClassName(!!errors.contactPerson)} />
        </FormField>
        <FormField label="Số điện thoại" htmlFor="phone" error={errors.phone?.message}>
          <input id="phone" {...register('phone')} className={inputClassName(!!errors.phone)} />
        </FormField>
        <div className="sm:col-span-2">
          <FormField label="Email" htmlFor="email" error={errors.email?.message}>
            <input id="email" type="email" {...register('email')} className={inputClassName(!!errors.email)} />
          </FormField>
        </div>
        <div className="sm:col-span-2">
          <FormField label="Địa chỉ" htmlFor="address" error={errors.address?.message}>
            <input id="address" {...register('address')} className={inputClassName(!!errors.address)} />
          </FormField>
        </div>
      </form>
    </Modal>
  );
}
