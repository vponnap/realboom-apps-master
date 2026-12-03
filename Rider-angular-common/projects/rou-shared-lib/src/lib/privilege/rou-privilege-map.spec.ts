import { ROU_PERMISSION_PRIVILEGES } from './rou-privilege-map';

const CODE_FORMAT = /^[A-Z][A-Z0-9_]*$/;

function screenKeys(prefix: string, exclude: string[]): string[] {
  return Object.keys(ROU_PERMISSION_PRIVILEGES).filter((k) => k.startsWith(prefix) && !exclude.includes(k));
}

function codesOf(keys: string[]): string[] {
  return keys.flatMap((k) => [...ROU_PERMISSION_PRIVILEGES[k]]);
}

describe('ROU_PERMISSION_PRIVILEGES', () => {
  it('maps every screen key to at least one privilege code in privilege.json form', () => {
    for (const [key, codes] of Object.entries(ROU_PERMISSION_PRIVILEGES)) {
      expect(codes.length, key).toBeGreaterThan(0);
      for (const code of codes) expect(code, key).toMatch(CODE_FORMAT);
    }
  });

  it('keeps known individual mappings', () => {
    expect(ROU_PERMISSION_PRIVILEGES['view_rides']).toEqual(['ADMIN_RIDE_LIST']);
    expect(ROU_PERMISSION_PRIVILEGES['view_users']).toEqual(['USER_LIST', 'UAM_USERS_MANAGE']);
    expect(ROU_PERMISSION_PRIVILEGES['view_train_tdr']).toEqual(['TRAIN_ADMIN_TDR_READ', 'TRAIN_ADMIN_TDR_FILINGS_READ']);
    expect(ROU_PERMISSION_PRIVILEGES['load_agent_wallet']).toEqual(['WALLET_AGENT_LOAD_CREATE']);
    expect(ROU_PERMISSION_PRIVILEGES['view_serviceability']).toEqual(['CONFIG_SERVICEABILITY_READ']);
    expect(ROU_PERMISSION_PRIVILEGES['view_vehicle_types']).toEqual(['CONFIG_VEHICLE_TYPE_LIST_READ']);
  });

  it('opens each franchise money screen with the privileges of its main read or list call', () => {
    expect([...ROU_PERMISSION_PRIVILEGES['view_franchise_fee_schedule']]).toEqual(['FRANCHISE_FEE_SCHEDULE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_commission_plans']]).toEqual(['COMMISSION_PLAN_LIST', 'COMMISSION_PLAN_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_referral_plans']]).toEqual(['REFERRAL_PLAN_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_payout_rules']]).toEqual(['PAYOUT_RULE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_franchise_rule_resolver']]).toEqual(['FRANCHISE_RULE_RESOLVE_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_payout_approvals']]).toEqual(['PAYOUT_REQUEST_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_franchise_ledger']]).toEqual(['LEDGER_ENTRY_LIST', 'COMMISSION_STATEMENT_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_driver_subscriptions']]).toEqual(['DRIVER_SUBSCRIPTION_PLAN_LIST', 'DRIVER_SUBSCRIPTION_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_driver_payouts']]).toEqual(['DRIVER_PAYOUT_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['record_offline_handover']]).toEqual(['WALLET_OFFLINE_HANDOVER_CREATE', 'WALLET_OFFLINE_SALES_HELD_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_ledger_check']]).toEqual(['FRANCHISE_SALE_CHECK_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_franchise_members']]).toEqual(['FRANCHISE_MEMBER_LIST']);
  });

  it('opens the franchise demand screen with its summary call only', () => {
    expect([...ROU_PERMISSION_PRIVILEGES['view_franchise_demand']]).toEqual(['FRANCHISE_DEMAND_SUMMARY_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_setup_checklist']]).toEqual(['FRANCHISE_SETUP_CHECKLIST_READ']);
  });

  it('opens the train area with any train screen privilege', () => {
    const expected = codesOf(screenKeys('view_train_', ['view_train_ops']));
    expect(expected.length).toBeGreaterThan(0);
    expect([...ROU_PERMISSION_PRIVILEGES['view_train_ops']]).toEqual(expected);
  });

  it('opens the matrimony portal with any matrimony screen privilege', () => {
    const expected = codesOf(screenKeys('view_matrimony_', []));
    expect([...ROU_PERMISSION_PRIVILEGES['view_matrimony']]).toEqual(expected);
  });

  it('opens the reports portal with any reports screen privilege', () => {
    const expected = codesOf(screenKeys('view_reports_', []));
    expect([...ROU_PERMISSION_PRIVILEGES['view_reports']]).toEqual(expected);
  });

  it('opens the admin wallet area with each admin wallet privilege exactly once', () => {
    const adminWalletKeys = screenKeys('view_wallet_', ['view_wallet_ops']);
    const expected = [...new Set(codesOf(adminWalletKeys))];
    const ops = ROU_PERMISSION_PRIVILEGES['view_wallet_ops'];
    expect([...ops]).toEqual(expected);
    expect(new Set(ops).size).toBe(ops.length);
    // WALLET_ADMIN_ACCOUNT_LIST unlocks two screens but is listed once.
    expect(ops.filter((c) => c === 'WALLET_ADMIN_ACCOUNT_LIST')).toHaveLength(1);
  });

  it('opens each QA automation dashboard on the privilege of its main read or list call', () => {
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_overview']]).toEqual(['CONFIG_QA_OVERVIEW_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_suites']]).toEqual(['CONFIG_QA_TEST_CASE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_failures']]).toEqual(['CONFIG_QA_FAILURE_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_executions']]).toEqual(['CONFIG_QA_TEST_CASE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_test_set_executions']]).toEqual(['CONFIG_QA_EXECUTION_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_executive_summary']]).toEqual(['CONFIG_QA_EXECUTIVE_SUMMARY_READ']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_test_cases']]).toEqual(['CONFIG_QA_TEST_CASE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_test_sets']]).toEqual(['CONFIG_QA_TEST_SET_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_endpoint_inventory']]).toEqual(['CONFIG_QA_ENDPOINT_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_test_case_studio']]).toEqual(['CONFIG_QA_STUDIO_CASE_LIST']);
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_api_documents']]).toEqual(['CONFIG_QA_DOCUMENT_LIST']);
    // The runs screen that was there first keeps its own key.
    expect([...ROU_PERMISSION_PRIVILEGES['view_qa_runs']]).toEqual(['CONFIG_QA_RUN_LIST']);
  });

  it('does not count the wallet home as an administrator key', () => {
    expect(ROU_PERMISSION_PRIVILEGES['wallet_home']).toContain('WALLET_AGENT_SELF_READ');
    expect(ROU_PERMISSION_PRIVILEGES['view_wallet_ops']).not.toContain('WALLET_AGENT_SELF_READ');
  });
});
