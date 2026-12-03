import { QaChartPoint } from '../qa-dashboard.models';

/** One line of the line chart: values oldest first, with the colour and the translation key of its legend text. */
export interface QaLineSeries {
  key: string;
  labelKey: string;
  color: string;
  values: Array<{ label: string; value: number }>;
}

/** A line of the line chart placed in the SVG viewBox. */
export interface QaPlacedLine {
  series: QaLineSeries;
  points: QaChartPoint[];
  polyline: string;
}
