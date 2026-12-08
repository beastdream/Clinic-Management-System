import { Badge } from '@/components/ui/Badge';
import { formatDate } from '@/lib/utils';
import {
  BATCH_STATUS_LABELS,
  BatchStatus,
  ExpiryState,
  PO_STATUS_LABELS,
  PurchaseOrderStatus,
  TRANSACTION_TYPE_LABELS,
} from '@/types/pharmacy';

export function ExpiryBadge({ state, expiryDate, daysToExpiry }: {
  state: ExpiryState;
  expiryDate: string;
  daysToExpiry: number;
}) {
  if (state === 'EXPIRED') {
    return (
      <Badge variant="destructive" title={`Hết hạn từ ${formatDate(expiryDate)}`}>
        Quá hạn {Math.abs(daysToExpiry)} ngày
      </Badge>
    );
  }
  if (state === 'NEAR_EXPIRY') {
    return <Badge variant="warning">Còn {daysToExpiry} ngày</Badge>;
  }
  return <Badge variant="success">Còn {daysToExpiry} ngày</Badge>;
}

export function BatchStatusBadge({ status }: { status: BatchStatus }) {
  const variant = status === 'ACTIVE' ? 'info' : status === 'DEPLETED' ? 'secondary' : 'destructive';
  return <Badge variant={variant}>{BATCH_STATUS_LABELS[status] ?? status}</Badge>;
}

export function PurchaseOrderStatusBadge({ status }: { status: PurchaseOrderStatus }) {
  const variant = status === 'RECEIVED' ? 'success' : status === 'DRAFT' ? 'warning' : 'secondary';
  return <Badge variant={variant}>{PO_STATUS_LABELS[status] ?? status}</Badge>;
}

export function TransactionTypeBadge({ type }: { type: string }) {
  const variant =
    type === 'IMPORT' || type === 'OPENING_BALANCE' || type === 'ADJUST_IN'
      ? 'success'
      : type === 'DISPENSE'
        ? 'info'
        : 'destructive';
  return <Badge variant={variant}>{TRANSACTION_TYPE_LABELS[type] ?? type}</Badge>;
}
