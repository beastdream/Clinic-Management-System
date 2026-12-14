import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  AlertTriangle,
  CalendarClock,
  ChevronRight,
  ClipboardList,
  PackageCheck,
  PackageX,
  Pill,
  Stethoscope,
  Wallet,
} from 'lucide-react';
import { pharmacyService } from '@/services/pharmacyService';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Skeleton } from '@/components/ui/LoadingSkeleton';
import { EmptyState, ErrorState } from '@/components/feedback/PageStates';
import { formatDate, formatVND } from '@/lib/utils';
import { unitLabel } from '@/types/pharmacy';
import { ExpiryBadge } from './components/PharmacyBadges';
import { useIsPharmacist } from './usePharmacyRole';

/** Bảng điều khiển của Dược sĩ: cảnh báo hạn dùng, tồn tối thiểu, phiếu nhập chờ xử lý. */
export const PharmacyDashboard: React.FC = () => {
  const query = useQuery({
    queryKey: ['pharmacy', 'dashboard'],
    queryFn: pharmacyService.getDashboard,
    refetchInterval: 60000,
  });
  const data = query.data?.data;
  const isPharmacist = useIsPharmacist();

  const kpis = data
    ? [
        isPharmacist
          ? { label: 'Đơn thuốc chờ cấp phát', value: String(data.pendingPrescriptions), icon: Stethoscope, tone: 'bg-teal-50 text-teal-600', href: '/pharmacy/dispensing' }
          : { label: 'Thuốc đang kinh doanh', value: String(data.activeMedicines), icon: Pill, tone: 'bg-teal-50 text-teal-600', href: '/pharmacy/medicines' },
        { label: 'Dưới tồn tối thiểu', value: String(data.lowStockCount), icon: AlertTriangle, tone: 'bg-amber-50 text-amber-600', href: '/pharmacy/inventory?tab=alerts' },
        { label: 'Lô cận hạn (≤ 90 ngày)', value: String(data.expiringSoonBatchCount), icon: CalendarClock, tone: 'bg-orange-50 text-orange-600', href: '/pharmacy/inventory?tab=alerts' },
        { label: 'Lô quá hạn chờ hủy', value: String(data.expiredBatchCount), icon: PackageX, tone: 'bg-rose-50 text-rose-600', href: '/pharmacy/inventory?tab=alerts' },
        { label: 'Phiếu nhập chờ nhập kho', value: String(data.draftPurchaseOrders), icon: ClipboardList, tone: 'bg-sky-50 text-sky-600', href: '/pharmacy/purchase-orders' },
        { label: 'Giá trị tồn (giá vốn)', value: formatVND(data.usableStockValue), icon: Wallet, tone: 'bg-emerald-50 text-emerald-600', href: '/pharmacy/inventory' },
      ]
    : [];

  return (
    <div className="space-y-6">
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-r from-teal-800 via-teal-700 to-slate-800 p-6 text-white shadow-lg md:p-8">
        <div className="relative z-10 space-y-1.5">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-teal-200">
            <PackageCheck className="h-4 w-4" />
            Khoa Dược · Kho thuốc
          </div>
          <h1 className="text-2xl font-extrabold tracking-tight md:text-3xl">Quản lý Dược & Kho thuốc</h1>
          <p className="max-w-2xl text-sm leading-relaxed text-teal-100">
            Cấp phát thuốc theo đơn, theo dõi tồn kho theo lô, cảnh báo hạn dùng (FEFO) và nhập kho từ nhà cung cấp.
          </p>
        </div>
        <div className="pointer-events-none absolute -bottom-12 -right-12 h-64 w-64 rounded-full bg-white/5" />
      </div>

      {query.isError && <ErrorState error={query.error} onRetry={() => query.refetch()} fallback="Không tải được số liệu kho dược." />}

      {query.isLoading ? (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-24 rounded-xl" />
          ))}
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
          {kpis.map((k) => {
            const Icon = k.icon;
            return (
              <Link key={k.label} to={k.href}>
                <Card className="h-full p-4 hover:border-teal-300">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-semibold text-slate-500">{k.label}</span>
                    <div className={`rounded-xl p-2 ${k.tone}`}>
                      <Icon className="h-4 w-4" />
                    </div>
                  </div>
                  <div className="mt-2 text-xl font-extrabold text-slate-900">{k.value}</div>
                </Card>
              </Link>
            );
          })}
        </div>
      )}

      {data && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader className="flex-row items-center justify-between space-y-0">
              <div>
                <CardTitle className="text-base">Lô thuốc cận hạn dùng</CardTitle>
                <CardDescription>Ưu tiên xuất trước theo nguyên tắc FEFO</CardDescription>
              </div>
              <Link to="/pharmacy/inventory?tab=alerts">
                <Button size="sm" variant="ghost" className="gap-1 text-xs">
                  Xem tất cả <ChevronRight className="h-3 w-3" />
                </Button>
              </Link>
            </CardHeader>
            <CardContent className="p-0">
              {data.expiringSoon.length === 0 ? (
                <EmptyState title="Không có lô nào cận hạn trong 90 ngày tới" />
              ) : (
                <ul className="divide-y divide-slate-100">
                  {data.expiringSoon.map((b) => (
                    <li key={b.id} className="flex items-center justify-between gap-3 px-6 py-3 text-sm">
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-slate-800">{b.medicineName}</p>
                        <p className="text-xs text-slate-500">
                          Lô {b.batchCode} · HSD {formatDate(b.expiryDate)} · Tồn {b.currentQuantity} {unitLabel(b.unit)}
                        </p>
                      </div>
                      <ExpiryBadge state={b.expiryState} expiryDate={b.expiryDate} daysToExpiry={b.daysToExpiry} />
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="flex-row items-center justify-between space-y-0">
              <div>
                <CardTitle className="text-base">Thuốc dưới mức tồn tối thiểu</CardTitle>
                <CardDescription>Chỉ tính số lượng còn hạn dùng</CardDescription>
              </div>
              <Link to="/pharmacy/purchase-orders?new=1">
                <Button size="sm" variant="outline" className="text-xs">
                  Lập phiếu nhập
                </Button>
              </Link>
            </CardHeader>
            <CardContent className="p-0">
              {data.lowStock.length === 0 ? (
                <EmptyState title="Tất cả thuốc đều đủ tồn tối thiểu" />
              ) : (
                <ul className="divide-y divide-slate-100">
                  {data.lowStock.map((m) => (
                    <li key={m.id} className="flex items-center justify-between gap-3 px-6 py-3 text-sm">
                      <div className="min-w-0">
                        <p className="truncate font-semibold text-slate-800">{m.name}</p>
                        <p className="text-xs text-slate-500">{m.genericName}</p>
                      </div>
                      <div className="text-right text-xs">
                        <p className="font-bold text-amber-700">
                          {m.usableStock} / {m.minStockAlert} {unitLabel(m.unit)}
                        </p>
                        <p className="text-slate-400">tồn / tối thiểu</p>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  );
};
