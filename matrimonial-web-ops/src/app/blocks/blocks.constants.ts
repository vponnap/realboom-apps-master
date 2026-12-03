import { RouCommonTableColumn } from 'rou-shared-lib';

import { OpsBlock } from '../shared/models/models';
import { cellDate } from '../shared/utils/table-cells';

export const BLOCKS_I18N = 'matrimonyOps.blocks.';

/** A column whose heading is a translation key, resolved when the table is rendered. */
export type BlocksKeyedColumn = Omit<RouCommonTableColumn<OpsBlock>, 'label'> & { labelKey: string };

export const BLOCKS_COLUMNS: BlocksKeyedColumn[] = [
  {
    key: 'blockerFullName',
    labelKey: `${BLOCKS_I18N}columns.blocker`,
    render: (block) => `${block.blockerFullName} (${block.blockerProfileId})`,
  },
  {
    key: 'blockedFullName',
    labelKey: `${BLOCKS_I18N}columns.blocked`,
    render: (block) => `${block.blockedFullName} (${block.blockedProfileId})`,
  },
  { key: 'createdAt', labelKey: `${BLOCKS_I18N}columns.when`, render: (block) => cellDate(block.createdAt) },
];

export const BLOCKS_EMPTY_KEY = `${BLOCKS_I18N}empty`;
