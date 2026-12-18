import { ProTable } from '@ant-design/pro-components';
import type { ProTableProps } from '@ant-design/pro-components';

export const DEFAULT_PAGE_SIZE = 10;
export const PAGE_SIZE_OPTIONS = [10, 20, 50];

/** 管理端统一分页表格：所有列表页都用同一个分页配置（每页条数、总数、快速跳转）。 */
export function PagedTable<T extends Record<string, any>, U extends Record<string, unknown> = Record<string, unknown>>(
  props: ProTableProps<T, U>,
) {
  const { pagination, ...rest } = props;
  return (
    <ProTable<T, U>
      {...rest}
      pagination={
        pagination === false
          ? false
          : {
              defaultPageSize: DEFAULT_PAGE_SIZE,
              showSizeChanger: true,
              showQuickJumper: true,
              showTotal: (total: number) => `共 ${total} 条`,
              pageSizeOptions: PAGE_SIZE_OPTIONS.map(String),
              ...(pagination ?? {}),
            }
      }
    />
  );
}
