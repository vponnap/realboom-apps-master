/** One funnel step: how many proposals reached it and what share of all that is. */
export interface FunnelStep {
  code: string;
  count: number;
  percent: number;
}

/** One franchise's proposals. */
export interface FunnelFranchiseRow {
  franchiseId: string;
  total: number;
  open: number;
  confirmed: number;
  declined: number;
}

/** What `GET /agent/franchise/reports/funnel` answers. */
export interface FunnelReport {
  days: number;
  total: number;
  open: number;
  confirmed: number;
  declined: number;
  funnel: FunnelStep[];
  byStage: Record<string, number>;
  byFranchise: FunnelFranchiseRow[];
  complaints: { open: number; escalated: number };
}
