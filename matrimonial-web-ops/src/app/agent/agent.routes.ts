import { Routes } from '@angular/router';

import { MATRIMONY_AGENT_SCREEN_KEYS, SCREEN_KEY_ROUTE_DATA } from '../shared/constants/screen-keys';
import { AddCustomer } from './add-customer/add-customer';
import { CustomerConsentPage } from './customers/customer-consent';
import { AgentReassign } from './reassign/agent-reassign';
import { AgentComplaints } from './quality/agent-complaints';
import { AgentRatings } from './quality/agent-ratings';
import { Funnel } from './reports/funnel';
import { CustomerMedia } from './customers/customer-media';
import { AgentDashboard } from './dashboard/agent-dashboard';
import { AgentBiodata } from './franchise/biodata/agent-biodata';
import { AgentProposalDetail } from './franchise/proposals/agent-proposal-detail';
import { AgentProposals } from './franchise/proposals/agent-proposals';
import { MATRIMONY_ROUTE_PERMISSIONS as P, ROUTE_PERMISSION_DATA_KEY as PERM } from '../shared/guards/access.constants';

/** The agent area's routes. Each leaf carries its own screen key (the audit reporter reads the deepest one). */
export const AGENT_ROUTES: Routes = [
  { path: '', component: AgentDashboard, data: { [PERM]: P.agentDashboard, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.dashboard } },
  { path: 'add-customer', component: AddCustomer, data: { [PERM]: P.agentAddCustomer, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.addCustomer } },
  // The franchise (broker-led) flow: a customer's biodata and consent, and the proposals between two customers.
  { path: 'biodata', component: AgentBiodata, data: { [PERM]: P.agentBiodata, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.biodata } },
  { path: 'consent', component: CustomerConsentPage, data: { [PERM]: P.agentConsent, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.customerConsent } },
  { path: 'complaints', component: AgentComplaints, data: { [PERM]: P.agentComplaints, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.complaints } },
  { path: 'profile-media', component: CustomerMedia, data: { [PERM]: P.agentMedia, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.customerMedia } },
  { path: 'funnel', component: Funnel, data: { [PERM]: P.agentFunnel, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.funnel } },
  { path: 'ratings', component: AgentRatings, data: { [PERM]: P.agentRatings, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.ratings } },
  { path: 'reassign', component: AgentReassign, data: { [PERM]: P.agentReassign, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.reassign } },
  { path: 'proposals', component: AgentProposals, data: { [PERM]: P.agentProposals, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.proposals } },
  { path: 'proposals/:proposalId', component: AgentProposalDetail, data: { [PERM]: P.agentProposals, [SCREEN_KEY_ROUTE_DATA]: MATRIMONY_AGENT_SCREEN_KEYS.proposalDetail } },
];
