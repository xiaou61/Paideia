import type { ComponentRenderProps } from '@openuidev/react-lang'
import { useTriggerAction } from '@openuidev/react-lang'
import {
  Alert as UiAlert,
  AlertDescription,
  AlertTitle,
  Badge as UiBadge,
  Button as UiButton,
  Card as UiCard,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Markdown,
  Separator,
  Table as UiTable,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '@paideia/ui'

import { buildPaideiaLibrary } from './components'

type Props<T> = ComponentRenderProps<T>

function TextView({ props }: Props<{ text: string }>) {
  return <Markdown markdown={props.text} />
}

function BadgeView({ props }: Props<{ text: string; tone?: string }>) {
  return <UiBadge variant={(props.tone ?? 'default') as never}>{props.text}</UiBadge>
}

function MetricView({ props }: Props<{ label: string; value: string; hint?: string }>) {
  return (
    <div className="flex min-w-40 flex-1 flex-col gap-1 rounded-lg border border-border bg-card px-4 py-3">
      <span className="text-xs text-muted-foreground">{props.label}</span>
      <span className="text-2xl font-semibold leading-none text-card-foreground">{props.value}</span>
      {props.hint !== undefined && props.hint !== '' ? (
        <span className="text-xs text-muted-foreground">{props.hint}</span>
      ) : null}
    </div>
  )
}

function AlertView({ props }: Props<{ title?: string; message: string; tone?: string }>) {
  const variant = props.tone === 'destructive' ? 'destructive' : 'default'
  return (
    <UiAlert variant={variant}>
      {props.title !== undefined && props.title !== '' ? <AlertTitle>{props.title}</AlertTitle> : null}
      <AlertDescription>{props.message}</AlertDescription>
    </UiAlert>
  )
}

function TableView({ props }: Props<{ columns: string[]; rows: string[][]; caption?: string }>) {
  return (
    <UiTable>
      {props.caption !== undefined && props.caption !== '' ? (
        <caption className="mt-2 text-sm text-muted-foreground">{props.caption}</caption>
      ) : null}
      <TableHeader>
        <TableRow>
          {props.columns.map((column, index) => (
            <TableHead key={index}>{column}</TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {props.rows.map((row, rowIndex) => (
          <TableRow key={rowIndex}>
            {row.map((cell, cellIndex) => (
              <TableCell key={cellIndex}>{cell}</TableCell>
            ))}
          </TableRow>
        ))}
      </TableBody>
    </UiTable>
  )
}

function ListView({ props }: Props<{ items: string[]; ordered?: boolean }>) {
  const className = 'flex flex-col gap-1 text-sm'
  if (props.ordered === true) {
    return (
      <ol className={`${className} list-decimal pl-5`}>
        {props.items.map((item, index) => (
          <li key={index}>{item}</li>
        ))}
      </ol>
    )
  }
  return (
    <ul className={`${className} list-disc pl-5`}>
      {props.items.map((item, index) => (
        <li key={index}>{item}</li>
      ))}
    </ul>
  )
}

function DividerView() {
  return <Separator />
}

function ButtonView({
  props,
}: Props<{ label: string; tone?: string; action?: Parameters<ReturnType<typeof useTriggerAction>>[2] }>) {
  const triggerAction = useTriggerAction()
  return (
    <UiButton
      variant={(props.tone ?? 'default') as never}
      onClick={() => triggerAction(props.label, undefined, props.action)}
    >
      {props.label}
    </UiButton>
  )
}

function CardView({
  props,
  renderNode,
}: Props<{ title?: string; description?: string; children?: unknown }>) {
  const hasHeader = (props.title !== undefined && props.title !== '') || (props.description !== undefined && props.description !== '')
  return (
    <UiCard>
      {hasHeader ? (
        <CardHeader>
          {props.title !== undefined && props.title !== '' ? <CardTitle>{props.title}</CardTitle> : null}
          {props.description !== undefined && props.description !== '' ? (
            <CardDescription>{props.description}</CardDescription>
          ) : null}
        </CardHeader>
      ) : null}
      <CardContent className="flex flex-col gap-3">
        {props.children !== undefined ? renderNode(props.children) : null}
      </CardContent>
    </UiCard>
  )
}

function RowView({ props, renderNode }: Props<{ children?: unknown; gap?: number }>) {
  return (
    <div className="flex flex-wrap items-stretch gap-3" style={{ gap: props.gap }}>
      {props.children !== undefined ? renderNode(props.children) : null}
    </div>
  )
}

function StackView({ props, renderNode }: Props<{ title?: string; children?: unknown }>) {
  return (
    <div className="flex flex-col gap-4">
      {props.title !== undefined && props.title !== '' ? (
        <h2 className="text-lg font-semibold text-foreground">{props.title}</h2>
      ) : null}
      {props.children !== undefined ? renderNode(props.children) : null}
    </div>
  )
}

/** 映射到 @paideia/ui 的真实组件库。 */
export const paideiaLibrary = buildPaideiaLibrary({
  Text: TextView,
  Badge: BadgeView,
  Metric: MetricView,
  Alert: AlertView,
  Table: TableView,
  List: ListView,
  Divider: DividerView,
  Button: ButtonView,
  Card: CardView,
  Row: RowView,
  Stack: StackView,
})
