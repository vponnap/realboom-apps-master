import { ChangeDetectorRef, Component, Input, OnDestroy, OnInit } from '@angular/core';
import { ApexAxisChartSeries, ApexChart, ApexXAxis, ApexTitleSubtitle, ApexDataLabels, ApexNonAxisChartSeries, ApexLegend, ApexFill, ApexGrid, ApexPlotOptions, ApexTooltip, ApexTheme, ApexResponsive, ApexStroke } from 'ng-apexcharts';
import { ThemeService } from '../../shared/service/theme.service';
import { Subscription } from 'rxjs';
import { DashboardGraphService } from '../service/dashboard-graph.service';
import { HttpClient } from '@angular/common/http';
import { PostService } from '../service/post.service';
import { APIPath } from '../api-enum';
import { DASHBOARD_FREQUENCY_FILTERS, DASHBOARD_REPORT_FORMAT_FILTERS } from './dashboard-graph.constants';
import { isDarkTheme } from './dashboard-graph.helpers';

@Component({
  selector: 'app-dashboard-graph',
  standalone: false,
  templateUrl: './dashboard-graph.component.html',
  styleUrl: './dashboard-graph.component.scss'
})
export class DashboardGraphComponent implements OnInit, OnDestroy {
  @Input() graphId!: any;
  linechart = 'LINE';
  horizonalBarChart = 'H_BAR';
  horizontalStack = 'H_STACKED';
  verticalStack = 'V_STACKED';
  piechart = 'PIE';
  donutChart = 'DONUT_CHART';
  semidonutChart = 'SEMI_DONUT_CHART';
  barChartOptions!: ChartOptionsForLineAndBar;
  lineChartOptions!: ChartOptionsForLineAndBar
  horizonalbarChartOptions!: ChartOptionsForHorizonalbar;
  stackedVerticalChartOptions!: ChartOptionsForStacked;
  stackedHorizontalChartOptions!: ChartOptionsForHorizontalStacked;
  pieChartOptions!: ChartOptionsForPie;
  donutChartOptions!: ChartOptionsForDonut;
  semidonutChartOptions!: ChartOptionsForSemiDonut;
  polarAreaChartOption!: ChartOptionsForPolarArea;
  radialBarChartOption!: RadialChartOptions;
  dumbBellChartOption!: dumbBellChartOptions;
  private themeSubscription!: Subscription;
  chart!: string;
  chartType!: ApexChart;
  chartTitle!: ApexTitleSubtitle;
  // chartXaxis!: ApexXAxis;
  chartXaxis: ApexXAxis = {};
  chartLabels!: string[];
  chartColors!: string[];
  chartResponsive!: ApexResponsive[];
  chartSeriesData!: any;
  filterSelected: string = 'LAST_7_DAYS';
  filterSelectedforReportFormat: string = 'XLSX';
  filters = DASHBOARD_FREQUENCY_FILTERS;
  filtersForReportFormats = DASHBOARD_REPORT_FORMAT_FILTERS;
  popfilters = ['POP', 'PG1', 'PG2', 'PG3', 'PG4', 'PG5',]
  popEffeciencyFilters = ['Txn/s', 'Success', 'Cost']
  paymentMethods = ['Cards', 'Wallets', 'Netbanking', 'Upi']
  rData: number = 7;
  datalabels!: ApexDataLabels;
  constructor(public themeService: ThemeService, public graphService: DashboardGraphService, private cdr: ChangeDetectorRef,
    public postService: PostService, public http: HttpClient
  ) {
  }
  private subscriptions: Subscription = new Subscription();
  reportFrequencyEnum!: string;
  ngOnInit(): void {
    // this.updateChart();
    // this.subscriptions.add(
    //   this.langService.language$.subscribe((language) => {
    //     this.langCall(language);
    //   })
    // );
    this.getGraphsWithFilter(this.filterSelected, this.graphId, this.filterSelectedforReportFormat);
  }
  graphName!: string;
  getGraphsWithFilter(filter: string, graphId: string, reportFormat: string) {
    switch (graphId) {
      case 'DASHBOARD_REPORTS_ENGINE':
        this.graphName = "REPORTS_BY_SLOTS";
        filter = filter;
        break;
      case 'DASHBOARD_REPORTS_DISTRIBUTION':
        this.graphName = "REPORT_TYPE_DISTRIBUTION";
        filter = filter;
        break;
      case 'DASHBOARD_CHANNEL_PERFORMANCE':
        this.graphName = "DELIVERY_CHANNEL_PERFORMANCE";
        filter = filter;
        break;
      default:
        this.graphName = graphId;
        break;
    }
    let obj = {
      "graphName": this.graphName,
      "frequencyEnum": filter,
      "reportFormat": reportFormat
    }
    this.postService.doPost(APIPath.DASHBOARD_ANALYTICS, obj,).subscribe((res: any) => {
      this.chartSeriesData = res.responseObject.data;
      this.chartLabels = res.responseObject.labels;
      if (graphId === 'DASHBOARD_CHANNEL_PERFORMANCE') {
        this.chartXaxis = res.responseObject.xaxis;
      }
      if (graphId === 'DASHBOARD_REPORTS_DISTRIBUTION') {
        this.chartSeriesData = res.responseObject.data;
      }
      this.updateChart();
    }, err => {
      console.log(err);
    })
  }
  ngOnDestroy(): void {
    this.themeSubscription?.unsubscribe();
  }
  updateChart() {
    this.themeSubscription?.unsubscribe();
    this.themeSubscription = this.themeService.theme$.subscribe((theme) => {
      this.updateChartTheme(theme);
      // this.subscriptions.add(
      //   this.langService.language$.subscribe((language) => {
      //     this.langCall(language);
      //   })
      // );
    });
  }
  updateChartTheme(theme: any) {
    if (this.graphId === 'PAYMENTS_STACKED_CHART') {
      this.filterSelected = 'Current Year';
    }
    this.chart = this.graphService.getChart(this.graphId);
    this.chartType = this.graphService.getChartType(this.graphId);
    this.chartTitle = this.graphService.getGraphTitle(this.graphId);
    // this.chartXaxis = this.graphService.getxAxis(this.graphId, this.filterSelected);
    // this.chartLabels = this.graphService.getLabels(this.graphId);
    this.chartColors = this.graphService.getChartColors(theme);
    this.chartResponsive = this.graphService.getchartResponsive(this.graphId);
    switch (this.chart) {
      case 'LINE_CHART':
        this.lineChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          xaxis: this.chartXaxis,
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          fill: {
            opacity: 1
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light' // Initial tooltip theme
          },
          dataLabels: {
            enabled: false   // disables labels
          },
          colors: this.chartColors
        };
        break;
      case 'H_BAR_CHART':
        // Horizontal  Bar Chart Configuration
        this.horizonalbarChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          // title: this.chartTitle,
          xaxis: this.chartXaxis,
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          plotOptions: {
            bar: {
              horizontal: true
            }
          },
          dataLabels: {
            enabled: true,
            formatter: function (val: number) {
              return new Intl.NumberFormat('en-IN', {
                style: 'currency',
                currency: 'INR'
              }).format(val);
            }
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light', // Initial tooltip theme
            y: {
              formatter: function (val: number) {
                return new Intl.NumberFormat('en-IN', {
                  style: 'currency',
                  currency: 'INR'
                }).format(val);
              }
            }
          },
          colors: this.chartColors
        };
        break;
      case 'V_BAR_CHART':
        this.barChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          fill: {
            opacity: 1
          },
          dataLabels: {
            enabled: false
          },
          tooltip: {
            enabled: true
          },
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
        break;
      case 'H_STACKED_CHART':
        // Horizontal Stacked Bar Chart Configuration
        this.stackedHorizontalChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          stroke: {
            width: 1,
            colors: ['#fff']
          } as any,
          plotOptions: {
            bar: {
              horizontal: true
            }
          },
          xaxis: this.chartXaxis,
          responsive: this.chartResponsive,
          fill: {
            opacity: 1,
          },
          legend: {
            position: 'top',
            horizontalAlign: 'left'
          },
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light' // Initial tooltip theme
          },
          colors: this.chartColors,
        };
        break;
      case 'V_BASIC_STACKED_CHART':
        // Vertical Stacked Bar Chart Configuration
        this.stackedVerticalChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          // title: this.chartTitle,
          xaxis: this.chartXaxis,
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light' // Initial tooltip theme
          },
          colors: this.chartColors
        };
        break;
      case 'V_STACKED_CHART':
        // Vertical Stacked Bar Chart Configuration
        this.stackedVerticalChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          // title: this.chartTitle,
          xaxis: this.chartXaxis,
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light' // Initial tooltip theme
          },
          colors: this.chartColors
        };
        break;
      case 'PIE_CHART':
        this.chartSeriesData = this.chartSeriesData.map((x: any) => Number(x));
        this.pieChartOptions = {
          series: this.chartSeriesData,
          chart: this.chartType,
          labels: this.chartLabels,
          dataLabels: {
            enabled: true,
            style: { fontSize: '14px', fontWeight: 'bold' },
            formatter: function (val, opts) {
              const value = opts?.w.globals.series[opts?.seriesIndex];
              const percentage = Number(val).toFixed(0) + "%";
              return `(${percentage})`;
            }
          },
          // dataLabels: {
          //   enabled: true,
          //   formatter: function (val, opts) {
          //     const value = opts?.w.globals.series[opts?.seriesIndex];
          //     const percent = Number(val).toFixed(0) + "%";
          //     return `${value} (${percent})`;
          //   },
          //   style: {
          //     fontSize: '14px',
          //     fontWeight: 'bold',
          //     colors: ['#fff']
          //   }
          // },
          plotOptions: {
            pie: {
              dataLabels: {
                offset: -10,
                minAngleToShowLabel: 0
              }
            }
          },
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light' // Initial tooltip theme
          },
          legend: {
            show: true,
            position: 'top',
            horizontalAlign: 'center',
            fontSize: '14px',
            itemMargin: {
              horizontal: 10,
              vertical: 5
            },
            formatter: function (seriesName, opts) {
              const value = opts?.w.globals.series[opts?.seriesIndex];
              return `${seriesName}: ${value}`;
            }
          },
          colors: this.chartColors
        };
        break;
      case 'DONUT_CHART':
        //donut chart Configuration
        this.donutChartOptions = {
          series: this.chartSeriesData,  //must be numeric to get the 100% width
          chart: this.chartType,
          labels: this.chartLabels,
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
        break;
      case 'SEMI_DONUT_CHART':
        //semi donut Configuration
        this.semidonutChartOptions = {
          series: this.generateRandomData(this.rData),
          chart: this.chartType,
          // title: this.chartTitle,
          labels: this.chartLabels,
          plotOptions: {
            pie: {
              startAngle: -90,
              endAngle: 90,
              offsetY: 10
            }
          },
          grid: {
            padding: {
              bottom: -80
            }
          },
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
        break;
      case 'POLAR_AREA_CHART':
        this.polarAreaChartOption = {
          series: this.generateRandomData(this.rData),
          chart: this.chartType,
          // title: this.chartTitle,
          labels: this.chartLabels,
          stroke: {
            colors: ["#fff"]
          },
          fill: {
            opacity: 0.8
          },
          responsive: this.chartResponsive,
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
        break;

      case 'RADIAL_BAR_CHART':
        this.radialBarChartOption = {
          series: this.generateRandomDecreasingData(this.rData),
          // series: [76,67,61,90],
          chart: this.chartType,
          // title: this.chartTitle,
          xaxis: this.chartXaxis,
          labels: this.chartLabels,
          responsive: this.chartResponsive,
          plotOptions: {
            radialBar: {
              offsetY: 0,
              startAngle: 0,
              endAngle: 270,
              hollow: {
                margin: 5,
                size: '30%',
                background: 'transparent',
                image: undefined,
              },
              dataLabels: {
                name: {
                  fontSize: "22px"
                },
                value: {
                  fontSize: "16px"
                }
              }
            }
          },
          legend: {
            show: true,
            floating: true,
            fontSize: "12px",
            position: "left",
            // offsetX: 50,
            // offsetY: 10,
            offsetX: 200,
            offsetY: 10,
            labels: {
              useSeriesColors: true
            },
            formatter: function (seriesName, opts) {
              return seriesName + ":  " + opts?.w.globals.series[opts?.seriesIndex];
            },
            itemMargin: {
              horizontal: 3
            }
          },
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
        break;
      case 'DUMBBELL_CHART':
        this.dumbBellChartOption = {
          series: [
            {
              data: [
                {
                  x: 'WEEK4',
                  y: [25, 180]
                },
                {
                  x: 'WEEK3',
                  y: [60, 200]
                },
                {
                  x: 'WEEK2',
                  y: [80, 250]
                },
                {
                  x: 'WEEK1',
                  y: [32, 41]
                },
              ]
            }
          ],
          grid: {
            xaxis: {
              lines: {
                show: true
              }
            },
            yaxis: {
              lines: {
                show: false
              }
            }
          },
          legend: {
            show: false,
            showForSingleSeries: true,
            position: 'top',
            horizontalAlign: 'left',
            customLegendItems: ['Mins', 'Hour']
          },
          fill: {
            type: 'gradient',
            gradient: {
              gradientToColors: ['#36BDCB'],
              inverseColors: false,
              stops: [0, 100]
            }
          },
          // series: [76,67,61,90],
          chart: this.chartType,
          // title: this.chartTitle,
          responsive: this.chartResponsive,
          plotOptions: {
            bar: {
              horizontal: true,
              isDumbbell: true,
              dumbbellColors: [['#EC7D31', '#36BDCB']]
            }
          },
          theme: {
            mode: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          tooltip: {
            theme: isDarkTheme(theme) ? 'dark' : 'light'// Set initial theme
          },
          colors: this.chartColors
        };
    }
  }
  generateRandomData(size: number): number[] {
    return Array.from({ length: size }, () => Math.floor(Math.random() * 100) + 10);
  }
  generateRandomIncreasingData(size: number): number[] {
    let current = Math.floor(Math.random() * 10) + 10; // Start with a random base value
    return Array.from({ length: size }, () => {
      current += Math.floor(Math.random() * 10); // Increment by a random value
      return current;
    });
  }
  generateRandomRangeData(size: number, ranges: { min: number; max: number }[]): number[] {
    return Array.from({ length: size }, (_, i) => {
      const { min, max } = ranges[i];
      return Math.floor(Math.random() * (max - min + 1)) + min;
    });
  }
  generateRandomDecreasingDataforPopEfficiency(size: number): number[] {
    // Generate random numbers
    const randomNumbers = Array.from({ length: size }, () => Math.floor(Math.random() * 100));

    // Sort in descending order
    return randomNumbers.sort((a, b) => b - a);
  }
  generateRandomDecreasingDataforPop(size: number): number[] {
    // Generate random numbers
    const randomNumbers = Array.from({ length: size }, () => Math.floor(Math.random() * 100) + 10);

    // Sort in descending order
    return randomNumbers.sort((a, b) => b - a);
  }

  generateRandomDecreasingData(size: number): number[] {
    if (size < 1) {
      throw new Error("Size must be at least 1");
    }

    // Generate the first value in the range of 85 to 94
    const firstValue = Math.floor(Math.random() * 10) + 85;

    // Remaining value to distribute
    let remaining = 100 - firstValue;

    // Generate the remaining values proportionally
    const remainingValues = Array.from({ length: size - 1 }, (_, index) => {
      const value = Math.random() * remaining;
      remaining -= value;
      return Math.round(value);
    });

    // Adjust the last value to ensure the sum equals 100
    if (remainingValues.length > 0) {
      remainingValues[remainingValues.length - 1] += Math.round(remaining);
    }

    // Combine first value with the rest, then sort in descending order
    const result = [firstValue, ...remainingValues].sort((a, b) => b - a);

    // Ensure all values are integers and sum up to 100
    const total = result.reduce((sum, val) => sum + val, 0);
    if (total !== 100) {
      const diff = 100 - total;
      result[result.length - 1] += diff;
    }

    return result;
  }


  generateStackedRiskFraudRandomData(size: number): number[] {
    return Array.from({ length: size }, () => Math.floor(Math.random() * 5) + 1);
  }
  generateStackedRandomData(size: number): number[] {
    return Array.from({ length: size }, () => Math.floor(Math.random() * 5000) + 100);
  }
  // getGraphsWithFilter(value: any) {
  //   this.rData = this.filterXAxis(value);
  //   this.updateChart();
  // }
  getGraphsWithFilterofPopPg(value: any) {
    this.updateChart();
  }

  filterXAxis(filter: string) {
    let axis
    switch (filter) {
      case 'Last 7 Days':
        axis = 7
        break;
      case 'Current Month':
        axis = 4
        break;
      case 'Last 30 Days':
        axis = 4
        break;
      case 'Current Year':
        axis = 6
        break;
      default:
        axis = 6
        break;
    }
    return axis;
  }

  generateRandomSeriesData() {
    return [
      {
        name: 'JIO',
        group: 'budget',
        data: Array.from({ length: 5 }, () => Math.floor(Math.random() * 50000) + 10000)
      },
      {
        name: 'RealBoom',
        group: 'actual',
        data: Array.from({ length: 5 }, () => Math.floor(Math.random() * 50000) + 10000)
      },
      // {
      //   name: 'Razorpay',
      //   group: 'budget',
      //   data: Array.from({ length: 5 }, () => Math.floor(Math.random() * 50000) + 10000)
      // },
      // {
      //   name: 'Pinelabs',
      //   group: 'actual',
      //   data: Array.from({ length: 5 }, () => Math.floor(Math.random() * 50000) + 10000)
      // }
    ] as ApexAxisChartSeries;
  }

  generateCategories(): string[] {
    return ['Asia', 'Europe', 'UK', 'US', 'India'];
  }

  // shuffleColors(colorsArray: string[]): string[] {
  //   return colorsArray.sort(() => Math.random() - 0.5);
  // }
  // ngDoCheck() {
  //   this.langCall();
  // }
  // langCall(language: string) {
  // switch (this.langService.localeLanguage) {
  //   language
  //   switch (language) {
  //     case 'hi':
  //       this.chartLabels = this.langService.getLabelsInHindi(this.graphId);
  //       this.chartTitle = this.langService.getGraphTitleInHindi(this.graphId);
  //       this.chartXaxis = this.langService.getxAxisInHindi(this.graphId, this.filterSelected);
  //       break;
  //     case 'es':
  //       this.chartXaxis = this.langService.getxAxisInSpanish(this.graphId, this.filterSelected);
  //       this.chartLabels = this.langService.getLabelsInSpanish(this.graphId);
  //       this.chartTitle = this.langService.getGraphTitleInSpanish(this.graphId);
  //       break;
  //     case 'zh':
  //       this.chartXaxis = this.langService.getxAxisInChinese(this.graphId, this.filterSelected);
  //       this.chartLabels = this.langService.getLabelsInChinese(this.graphId);
  //       this.chartTitle = this.langService.getGraphTitleInChinese(this.graphId);
  //       break;
  //     case 'ar':
  //       this.chartXaxis = this.langService.getxAxisInArabic(this.graphId, this.filterSelected);
  //       this.chartLabels = this.langService.getLabelsInArabic(this.graphId);
  //       this.chartTitle = this.langService.getCGraphTitleInArabic(this.graphId);
  //       break;
  //     default:
  //       this.chartXaxis = this.graphService.getxAxis(this.graphId, this.filterSelected);
  //       this.chartLabels = this.graphService.getLabels(this.graphId);
  //       this.chartTitle = this.graphService.getGraphTitle(this.graphId);
  //       break;
  //   }
  // }
}
export type ChartOptionsForLineAndBar = {
  colors?: string[];
  series: ApexAxisChartSeries | number[];
  chart: ApexChart;
  xaxis?: ApexXAxis;
  // yaxis?: ApexYAxis;
  // title?: ApexTitleSubtitle;
  dataLabels?: ApexDataLabels;
  labels?: string[];
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
  fill: ApexFill;
};

export type ChartOptionsForHorizonalbar = {
  colors?: string[];
  theme: ApexTheme;
  tooltip: ApexTooltip
  series: ApexAxisChartSeries | number[];
  chart: ApexChart;
  xaxis?: ApexXAxis;
  // yaxis?: ApexYAxis;
  // title?: ApexTitleSubtitle;
  dataLabels?: ApexDataLabels;
  labels?: string[];
  plotOptions: ApexPlotOptions
  responsive: ApexResponsive[];
};

export type ChartOptionsForDonut = {
  colors?: string[];
  series: ApexAxisChartSeries | number[];
  chart: ApexChart;
  xaxis?: ApexXAxis;
  // yaxis?: ApexYAxis;
  // title?: ApexTitleSubtitle;
  dataLabels?: ApexDataLabels;
  labels?: string[];
  // responsive: any,
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
};

export type ChartOptionsForSemiDonut = {
  colors?: string[];
  plotOptions: ApexPlotOptions;
  grid: ApexGrid;
  series: ApexAxisChartSeries | number[];
  chart: ApexChart;
  xaxis?: ApexXAxis;
  // yaxis?: ApexYAxis;
  // title?: ApexTitleSubtitle;
  dataLabels?: ApexDataLabels;
  labels?: string[];
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
};
export type ChartOptionsForPie = {
  colors?: string[];
  series: ApexNonAxisChartSeries;
  chart: ApexChart;
  labels: any;
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
  dataLabels: ApexDataLabels;
  legend?: ApexLegend;
  plotOptions?: ApexPlotOptions;
  // fill: ApexFill;
  // title: any;
};
export type ChartOptionsForStacked = {
  colors?: string[];
  series: ApexAxisChartSeries | number[]; // Array of data series
  chart: ApexChart;
  xaxis: ApexXAxis;
  // title: any;
  // yaxis?: ApexYAxis;
  // dataLabels?: ApexDataLabels;
  // grid?: ApexGrid;
  // legend?: ApexLegend;
  // plotOptions?: ApexPlotOptions;
  // tooltip?: ApexTooltip;
  // colors?: string[];
  // fill?: ApexFill;
  // responsive?: ApexResponsive[];
  // stroke: any;
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
};

export type ChartOptionsForHorizontalStacked = {
  // title: any;
  series: any; // Array of data series
  chart: ApexChart;
  xaxis: ApexXAxis;
  // yaxis?: ApexYAxis;
  dataLabels?: ApexDataLabels;
  // grid?: ApexGrid;
  legend?: ApexLegend;
  plotOptions?: ApexPlotOptions;
  // tooltip?: ApexTooltip;
  colors?: string[];
  fill?: ApexFill;
  // responsive?: ApexResponsive[];
  stroke: ApexStroke;
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
};

export type ChartOptionsForPolarArea = {
  series: ApexNonAxisChartSeries; // Array of data series
  chart: ApexChart;
  stroke: ApexStroke;
  fill: ApexFill;
  responsive: ApexResponsive[];
  colors?: string[];
  labels: any;
  theme: ApexTheme;
  tooltip: ApexTooltip;
  // dataLabels: ApexDataLabels;
  // fill: ApexFill;
  // title: any;
}
export type RadialChartOptions = {
  colors?: string[];
  series: ApexAxisChartSeries | number[];
  chart: ApexChart;
  xaxis?: ApexXAxis;
  // yaxis?: ApexYAxis;
  // title?: ApexTitleSubtitle;
  dataLabels?: ApexDataLabels;
  labels?: string[];
  theme: ApexTheme;
  tooltip: ApexTooltip;
  responsive: ApexResponsive[];
  plotOptions: ApexPlotOptions;
  legend: ApexLegend;
};

export type dumbBellChartOptions = {
  series: ApexAxisChartSeries;
  chart: ApexChart;
  // dataLabels: ApexDataLabels;
  plotOptions: ApexPlotOptions;
  // stroke: ApexStroke;
  // xaxis: ApexXAxis;
  // yaxis: ApexYAxis;
  colors: string[];
  fill: ApexFill;
  legend: ApexLegend;
  // title: ApexTitleSubtitle;
  grid: ApexGrid;
  responsive: ApexResponsive[];
  theme: ApexTheme;
  tooltip: ApexTooltip;
};