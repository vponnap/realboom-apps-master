import { NgModule } from '@angular/core';
import { RouterModule } from '@angular/router';

import { SharedModule } from '../shared/shared-module';
import { AddCustomer } from './add-customer/add-customer';
import { CustomerConsentPage } from './customers/customer-consent';
import { AgentReassign } from './reassign/agent-reassign';
import { AgentComplaints } from './quality/agent-complaints';
import { AgentRatings } from './quality/agent-ratings';
import { Funnel } from './reports/funnel';
import { CustomerMedia } from './customers/customer-media';
import { AGENT_ROUTES } from './agent.routes';
import { AgentDashboard } from './dashboard/agent-dashboard';
import { AgentBiodata } from './franchise/biodata/agent-biodata';
import { AgentProposalDetail } from './franchise/proposals/agent-proposal-detail';
import { AgentProposals } from './franchise/proposals/agent-proposals';

/** The agent/associate's own area - everything here is served by /api/agent/**. */
@NgModule({
  declarations: [AgentDashboard, AddCustomer, AgentBiodata, AgentProposals, AgentProposalDetail, CustomerConsentPage, AgentReassign, AgentComplaints, AgentRatings, Funnel, CustomerMedia],
  imports: [SharedModule, RouterModule.forChild(AGENT_ROUTES)],
})
export class AgentModule {}
