import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ChevronDown, ClipboardList } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { Card } from '@/components/ui/Card';
import { EmptyState, ErrorState, LoadingRows, PageTitle } from '@/components/feedback/PageStates';
import { cn, formatDate, formatDateTime } from '@/lib/utils';
import type { Encounter } from '@/types/clinical';

/** Lịch sử khám bệnh: chỉ các lượt khám bác sĩ đã hoàn tất và khóa bệnh án. */
export const PortalRecordsPage: React.FC = () => {
  const [openId, setOpenId] = useState<string | null>(null);
  const query = useQuery({ queryKey: ['portal', 'encounters'], queryFn: portalService.getEncounters });
  const encounters = query.data?.data ?? [];

  return (
    <div className="space-y-5">
      <PageTitle
        icon={ClipboardList}
        title="Kết quả khám bệnh"
        description="Chẩn đoán, sinh hiệu và hướng điều trị của các lần khám đã hoàn tất."
      />
      <Card>
        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : encounters.length === 0 ? (
          <EmptyState title="Chưa có kết quả khám" description="Kết quả sẽ hiển thị sau khi bác sĩ hoàn tất bệnh án." />
        ) : (
          <ul className="divide-y divide-slate-100">
            {encounters.map((e) => {
              const open = openId === e.id;
              return (
                <li key={e.id}>
                  <button
                    type="button"
                    onClick={() => setOpenId(open ? null : e.id)}
                    className="flex w-full items-center justify-between gap-3 px-5 py-4 text-left hover:bg-slate-50"
                  >
                    <div className="space-y-0.5">
                      <p className="text-xs text-slate-500">{formatDateTime(e.encounterDateTime)}</p>
                      <p className="font-semibold text-slate-800">{e.diagnosis}</p>
                      <p className="text-xs text-slate-500">
                        {e.doctorName ?? '—'}
                        {e.doctorSpecialty ? ` · ${e.doctorSpecialty}` : ''}
                        {e.icd10Code ? ` · ICD-10: ${e.icd10Code}` : ''}
                      </p>
                    </div>
                    <ChevronDown className={cn('h-5 w-5 shrink-0 text-slate-400 transition-transform', open && 'rotate-180')} />
                  </button>
                  {open && <EncounterDetail encounter={e} />}
                </li>
              );
            })}
          </ul>
        )}
      </Card>
    </div>
  );
};

function EncounterDetail({ encounter: e }: { encounter: Encounter }) {
  const vitals = [
    { label: 'Nhiệt độ', value: e.temperature != null ? `${e.temperature} °C` : null },
    { label: 'Huyết áp', value: e.bloodPressure ? `${e.bloodPressure} mmHg` : null },
    { label: 'Mạch', value: e.heartRate != null ? `${e.heartRate} lần/phút` : null },
    { label: 'Nhịp thở', value: e.respiratoryRate != null ? `${e.respiratoryRate} lần/phút` : null },
    { label: 'Cân nặng', value: e.weight != null ? `${e.weight} kg` : null },
    { label: 'Chiều cao', value: e.height != null ? `${e.height} cm` : null },
  ].filter((v) => v.value);

  return (
    <div className="space-y-4 bg-slate-50/60 px-5 pb-5 pt-1 text-sm">
      {vitals.length > 0 && (
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-6">
          {vitals.map((v) => (
            <div key={v.label} className="rounded-lg border border-slate-200 bg-white p-2">
              <div className="text-[11px] text-slate-500">{v.label}</div>
              <div className="font-semibold">{v.value}</div>
            </div>
          ))}
        </div>
      )}
      <Section title="Lý do khám" text={e.chiefComplaint} />
      <Section title="Chẩn đoán" text={e.diagnosis} />
      <Section title="Chẩn đoán kèm theo" text={e.secondaryDiagnoses} />
      <Section title="Hướng điều trị" text={e.treatmentPlan} />
      {(e.followUpDate || e.followUpNotes) && (
        <div className="rounded-lg border border-teal-200 bg-teal-50 p-3 text-teal-800">
          <strong>Hẹn tái khám:</strong> {e.followUpDate ? formatDate(e.followUpDate) : ''} {e.followUpNotes ?? ''}
        </div>
      )}
      <p className="font-mono text-[11px] text-slate-400">Mã lượt khám: {e.encounterCode}</p>
    </div>
  );
}

function Section({ title, text }: { title: string; text?: string }) {
  if (!text) return null;
  return (
    <div>
      <p className="text-xs font-semibold uppercase text-slate-500">{title}</p>
      <p className="whitespace-pre-line text-slate-800">{text}</p>
    </div>
  );
}
