import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { ApexTheme } from 'ng-apexcharts';

@Injectable({
  providedIn: 'root'
})
export class DashboardGraphService {
  fontSize!: number;
  constructor(
    public http: HttpClient,
  ) { }
  public getChart(graphID: string) {
    let chart: any;
    switch (graphID) {
      case 'DASHBOARD_REPORTS_ENGINE':
        chart = 'LINE_CHART';
        break;
      case 'DASHBOARD_CHANNEL_PERFORMANCE':
        chart = 'V_STACKED_CHART';
        break;
      case 'DASHBOARD_REPORTS_DISTRIBUTION':
        chart = 'PIE_CHART';
        break;
      case 'PAYMENT_POLAR_AREA_CHART':
        chart = 'POLAR_AREA_CHART';
        break;
      case 'PAYMENT_PAYMENT_METHOD_PIE_CHART':
        chart = 'DONUT_CHART';
        break;
      case 'PROCESSORS_SEMI_DONUT_CHART':
        chart = 'SEMI_DONUT_CHART';
        break;
      case 'PROCESSOR_RADIAL_BAR_CHART':
        chart = 'RADIAL_BAR_CHART';
        break;
      case 'DASHBOARD_TOP_5_MERCHANTS':
        chart = 'H_BAR_CHART';
        break;
      // case 'DASHBOARD_TOP_5_MERCHANTS':
      //   chart = 'V_BAR_CHART';
      //   break;
      case 'TRANSACTIONS_H_STACKED_CHART':
        chart = 'H_STACKED_CHART';
        break;
      case 'CUSTOMER_AVG_TIME_COMPETION':
        chart = 'DUMBBELL_CHART';
        break;
      default:
        break;
    }
    return chart;
  }

  public getChartType(graphID: string) {
    let chartType: any;
    switch (graphID) {
      case 'DASHBOARD_REPORTS_ENGINE':
        chartType = {
          type: 'area', toolbar: {
            show: false // Disables the toolbar menu
          },
          zoom: {
            enabled: false // This disables zoom
          },
        };
        break;
      case 'OVERVIEW_CUSTOMER_VISITS':
        // width: 1000, height: 350, 
        chartType = {
          type: 'line', toolbar: {
            show: false // Disables the toolbar menu
          }
        };
        break;
      case 'OVERVIEW_TRANSACTIONS':
        chartType = {
          type: 'polarArea', width: 535, toolbar: {
            show: false // Disables the toolbar menu
          }
        };
        break;
      // case 'H_STACKED_CHART':
      // chartType = {
      //   type: 'bar', toolbar: {
      //     show: false // Disables the toolbar menu
      //   },
      // };
      // break;
      case 'PAYMENTS_STACKED_CHART':
        // width: 450, height: 375,
        chartType = {
          type: 'bar', stacked: true, toolbar: {
            show: false // Disables the toolbar menu
          }
        };
        break;
      case 'PAYMENTS_REGION_WISE':
        chartType = {
          // width: 880, height: 340,
          type: 'bar', stacked: true, toolbar: {
            show: false // Disables the toolbar menu
          },
          plotOptions: {
            bar: {
              horizontal: true
            }
          }
        };
        break;
      // case 'OVERVIEW_PAYMENTS':
      //   // width: 418, height: 420 
      //   chartType = { type: 'donut', };
      //   break;
      case 'PROCESSOR_RADIAL_BAR_CHART':
        chartType = {
          // width: 360, height: 470,
          type: 'radialBar', toolbar: {
            show: false // Disables the toolbar menu
          },
        };
        break;
      // case 'DASHBOARD_TOP_5_MERCHANTS':
      //   chartType = {
      //     type: 'bar', width: 784, height: 420, toolbar: {
      //       show: false // Disables the toolbar menu
      //     },
      //     plotOptions: {
      //       bar: {
      //         horizontal: false
      //       }
      //     }
      //   };
      //   break;
      // case 'PAYMENTS_H_BAR_CHART':
      case 'DASHBOARD_TOP_5_MERCHANTS':
        chartType = {
          type: 'bar', width: 784, height: 420, toolbar: {
            show: false // Disables the toolbar menu
          }
        };
        break;
      case 'DASHBOARD_V_STACKED_CHART':
        chartType = {
          // type: 'bar', width: 600, height: 420, stacked: true, toolbar: {
          //   show: false // Disables the toolbar menu
          // }
          plotOptions: {
            bar: {
              horizontal: false,
              columnWidth: "55%",
              endingShape: "rounded"
            }
          },
        };
        break;
      case 'DASHBOARD_CHANNEL_PERFORMANCE':
        chartType = {
          // type: 'bar', width: 600, height: 420, stacked: true, toolbar: {
          //   show: false // Disables the toolbar menu
          // }  V_STACKED_CHART  Properties
          toolbar: {
            show: false // Disables the toolbar menu
          },
          plotOptions: {
            bar: {
              horizontal: false,
              columnWidth: "55%",
              endingShape: "rounded"
            }
          },
        };
        break;
      case 'TRANSACTIONS_H_STACKED_CHART':
        chartType = {
          type: 'bar', width: 784, height: 420, stacked: true, toolbar: {
            show: false // Disables the toolbar menu
          },
          plotOptions: {
            bar: {
              horizontal: true
            }
          }
        };
        break;
      case 'DASHBOARD_REPORTS_DISTRIBUTION':
        chartType = {
          width: 380,
          height: 350,
          type: "pie"
        }
        break;
      case 'PAYMENT_PAYMENT_METHOD_PIE_CHART':
        // width: 535, height: 420
        chartType = { type: 'donut', };
        break;
      case 'PROCESSORS_SEMI_DONUT_CHART':
        chartType = { type: 'donut', width: 600, height: 420 };
        break;
      case 'CUSTOMER_AVG_TIME_COMPETION':
        chartType = {
          type: 'rangeBar',
          zoom: {
            enabled: false
          }, toolbar: {
            show: false // Disables the toolbar menu
          },
        };
        break;
      default:
        break;
    }
    return chartType;
  }

  public getGraphTitle(graphID: string) {
    let graphTitle: any;
    switch (graphID) {
      case 'DASHBOARD_REPORTS_ENGINE':
        graphTitle = { text: 'reports.dashboard.graphs.reportsEngine', align: 'center' }
        break;
      case 'DASHBOARD_REPORTS_DISTRIBUTION':
        graphTitle = { text: 'reports.dashboard.graphs.reportTypeDistribution', align: 'center' }
        break;
      case 'DASHBOARD_CHANNEL_PERFORMANCE':
        graphTitle = { text: 'reports.dashboard.graphs.deliveryChannelPerformance', align: 'center' }
        break;
      default:
        break;
    }
    return graphTitle;
  }

  public getxAxis(graphID: string, filter: string) {
    let xaxis: any;
    switch (graphID) {
      case 'TRANSACTIONS_FAILED':
        xaxis = this.filterXAxis(filter);
        break;
      case 'PAYMENTS_SETTLEMENT_TYPE_LINE_CHART':
        xaxis = { categories: ['Real time', 'T+0', 'T+1', 'T+2', 'Other'] }
        break;
      case 'PROCESSOR_COST_OPTIMIZATIONLINE_CHART':
        xaxis = this.filterXAxis(filter);
        break;
      case 'OVERVIEW_ROUTING_ANALYSIS':
        xaxis = { categories: ['Asia', 'Europe', 'UK', 'US', 'India'] };
        break;
      case 'PROCESSOR_PAYMENT_METHODS':
        xaxis = { categories: ['Card', 'Netbanking', 'Wallets', 'Upi'] };
        break;
      case 'PAYMENTS_SETTLEMENT_TYPE':
        xaxis = { categories: ['Real time', 'T+0', 'T+1', 'T+2', 'Other'] }
        break;
      case 'TRANSACTIONS_TYPE':
        xaxis = { categories: ['Purchase', 'Refund', 'Dispute',] };
        break;
      case 'TRANSACTION_STATUS':
        xaxis = this.filterXAxis(filter);
        break;
      case 'OVERVIEW_RISK_FRAUD':
        xaxis = { categories: ['Week4', 'Week3', 'Week2', 'Week1'] }
        break;
      case 'PAYMENT_SETTLEMENT_CYCLE':
        xaxis = { categories: ['Real time', 'T+0', 'T+1', 'T+2', 'Other'] }
        break;
      case 'CUSTOMER_DROPOFF_TIMES':
        xaxis = { categories: ['6AM - 10AM', '10AM - 2PM', '2PM - 6PM', '6PM - 10PM', '10PM - 2AM', '2AM - 6AM'] };
        break;
      case 'PAYMENTS_STACKED_CHART':
        xaxis = this.filterXAxis(filter);
        break;
      case 'PAYMENTS_H_BAR_CHART':
        xaxis = this.filterXAxis(filter);
        break;
      case 'CUSTOMER_BROWSERS_USED':
        xaxis = { categories: ['Chrome', 'Firefox', 'Safari'] }
        break;
      case 'USER_EXPERIENCE_V_BAR_CHART':
        xaxis = this.filterXAxis(filter);
        break;
      case 'TRANSACTIONS_H_STACKED_CHART':
        xaxis = {
          categories: this.generateCategories(), labels: {
            formatter: (val: any) => {
              return (val / 1000).toFixed(1) + 'K';
            }
          }
        }
        break;
      case 'TRANSACTIONS_V_STACKED_CHART':
        xaxis = this.filterXAxis(filter);
        break;
      case 'PROCESSORS_SEMI_DONUT_CHART':
        xaxis = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      default:
        break;
    }
    return xaxis;
  }
  filterXAxis(filter: string) {
    let axis
    switch (filter) {
      case 'Last 7 Days':
        axis = { categories: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'] }
        break;
      case 'Current Month':
        axis = { categories: ['Week1', 'Week2', 'Week3', 'Week4'] }
        break;
      case 'Last 30 Days':
        axis = { categories: ['Week1', 'Week2', 'Week3', 'Week4'] }
        break;
      case 'Current Year':
        axis = { categories: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'July', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'] }
        break;
      default:
        axis = { categories: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'July', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'] }
        break;
    }
    return axis;
  }
  public getLabels(graphID: string) {
    let labels: any;
    switch (graphID) {
      case 'MERCHANT_PIE_CHART':
        labels = ['Cards', 'Wallets', 'Netbanking', 'Upi'];
        break;
      case 'OVERVIEW_PIE_CHART':
        labels = ['Approval', 'Declined', 'DropOff',];
        break;
      case 'TRANSACTIONS_PAYMENT_METHOD':
        labels = ['Approval', 'Declined', 'DropOff',];
        break;
      case 'OVERVIEW_POLAR_AREA_CHART':
        labels = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      case 'CUSTOMER_DECLINES':
        labels = ['Customer', 'Other',];
        break;
      case 'CUSTOMER_LOCATIONS':
        labels = ['Asia', 'UK', 'USA', 'Europe', 'Africa', 'Australia'];
        break;
      case 'PAYMENT_POLAR_AREA_CHART':
        labels = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      case 'OVERVIEW_PAYMENTS':
        labels = ['Success', 'Failed', 'Pending',];
        break;
      case 'CUSTOMER_DROPOFFS':
        labels = ['Drop off'];
        break;
      case 'OVERVIEW_TRANSACTIONS':
        labels = ['Success', 'Failed', 'DropOff',];
        break;
      case 'PROCESSOR_RADIAL_BAR_CHART':
        labels = ['PG1', 'PG2', 'PG3', 'PG4', 'PG5'];
        break;
      case 'PAYMENTS_DONUT_CHART':
        labels = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      case 'TRANSACTIONS_DONUT_CHART':
        labels = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      case 'TRANSACTIONS_RETRIES_DONUT_CHART':
        labels = ['RealBoom', 'Razorpay', 'Paypal', 'Paytm', 'Stripe'];
        break;
      default:
        break;
    }
    return labels;
  }
  public getchartResponsive(graphID: string) {
    let responsive: any;
    switch (graphID) {
      case 'DASHBOARD_REPORTS_DISTRIBUTION':
        responsive = [
          // For very small devices (mobile - portrait)
          {
            breakpoint: 480,
            options: {
              chart: {
                width: 200,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For small devices (mobile - landscape)
          {
            breakpoint: 600,
            options: {
              chart: {
                width: 300,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For medium devices (tablets - portrait)
          {
            breakpoint: 768,
            options: {
              chart: {
                width: 300,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For large devices (tablets - landscape)
          {
            breakpoint: 1024,
            options: {
              chart: {
                width: 300,
              },
              legend: {
                position: "right",
              },
            },
          },
          // For desktops
          {
            breakpoint: 1440,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          // For large desktops
          {
            breakpoint: 1920,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2000,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2200,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2400,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2600,
            options: {
              chart: {
                width: 650,
                height:500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2900,
            options: {
              chart: {
                width: 660,
                height: 475
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 3900,
            options: {
              chart: {
                width: 660,
                height: 475
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 5800,
            options: {
              chart: {
                width: 660,
                height: 475
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 7700,
            options: {
              chart: {
                width: 660,
                height: 475
              },
              legend: {
                position: "right",
              },
            },
          },
        ]
        break;
      case 'DASHBOARD_REPORTS_ENGINE':
        responsive = [
          // For very small devices (mobile - portrait) xs
          {
            breakpoint: 360,
            options: {
              chart: {
                width: 200,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For devices between 480px and 600px  small
          {
            breakpoint: 576, // This is the upper limit
            options: {
              chart: {
                width: 200, // Specific width for this range
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For devices between 601px and 768px  medium
          {
            breakpoint: 768,
            options: {
              chart: {
                width: 250, // Width for medium devices
                height: 350
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For devices between 769px and 1024px large
          {
            breakpoint: 992,
            options: {
              chart: {
                width: 780, // Width for larger tablets
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          // For devices between 769px and 1024px xtralarge
          {
            breakpoint: 1200,
            options: {
              chart: {
                width: 780, // Width for larger tablets
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          // For devices between 1025px and 1440px xtraxtralarge
          {
            breakpoint: 1440,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          // For devices above 1441px
          {
            breakpoint: 1920,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2000,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2200,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2400,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2600,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2900,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 3900,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 5800,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 7700,
            options: {
              chart: {
                width: 780,
                height: 500
              },
              legend: {
                position: "right",
              },
            },
          },
        ]
        break;
      case 'DASHBOARD_CHANNEL_PERFORMANCE':
        responsive = [
          // For very small devices (mobile - portrait)
          {
            breakpoint: 480,
            options: {
              chart: {
                width: 200,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For small devices (mobile - landscape)
          {
            breakpoint: 600,
            options: {
              chart: {
                width: 300,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For medium devices (tablets - portrait)
          {
            breakpoint: 768,
            options: {
              chart: {
                width: 400,
              },
              legend: {
                position: "bottom",
              },
            },
          },
          // For large devices (tablets - landscape)
          {
            breakpoint: 1024,
            options: {
              chart: {
                width: 600,
              },
              legend: {
                position: "right",
              },
            },
          },
          // For desktops
          {
            breakpoint: 1440,
            options: {
              chart: {
                width: 800,
              },
              legend: {
                position: "right",
              },
            },
          },
          // For large desktops
          {
            breakpoint: 1920,
            options: {
              chart: {
                width: 650,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2000,
            options: {
              chart: {
                width: 650,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2200,
            options: {
              chart: {
                width: 650,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2400,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2600,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 2900,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 3900,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 5800,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
          {
            breakpoint: 7700,
            options: {
              chart: {
                width: 600,
                height: 450
              },
              legend: {
                position: "right",
              },
            },
          },
        ]
        break;
    }
    return responsive;
  }
  generateCategories(): string[] {
    return ['PG', 'POS', 'IVR', 'POP'];
  }
  generateRoutingCategories(): string[] {
    return ['Asia', 'Europe', 'UK', 'US', 'India'];
  }
  public getChartColors(theme: string) {
    let chartColrs: any;
    switch (theme) {
      case 'light_mode':
        chartColrs = ([
          // "#14B8A6", // Light mint
          // "#C2EDE8", // Pale teal
          // '#B2DFDB',
          // '#00796B',
          // '#00BFA5'
          // '#3266D6',
          // '#4285F4',
          // '#71A3F7',
          // '#AOC2FA',
          // '#D1E1FC'


          // '#6F42C1',
          // '#007BFF',
          // '#00CCCC',
          // '#0DCFA0',
          // '#17A2BB'


          // "#3266D6",
          // "#4285F4",
          // "#71A3F7",
          // "#A0C2FA",
          // "#D1E1EC"
          // "#02AF82",
          // "#0876A2",
          // "#0095A9",
          // "#F3BC00",
          // "#02AF82",
          // "#7CBF3F",
          "#00e396",
          "#008ffb",
          "#ff4560",
          "#feb019",
          "#775dd0",

        ]);
        break;
      case 'dark_mode':
        chartColrs = this.shuffleColors([
          "#e8eaf6", // Light lavender indigo
          "#c5cae9", // Light indigo
          "#9fa8da", // Soft indigo
          "#7986cb", // Medium indigo
          "#5c6bc0", // Classic indigo
          "#3f51b5", // True indigo
          "#3949ab", // Deep indigo
          "#303f9f", // Dark indigo
          "#283593", // Very dark indigo
          "#1a237e"  // Deepest indigo
        ]);
        break;
      case 'theme1':
        chartColrs = ([
          "#0876A2",
          "#0095A9",
          "#F3BC00",
          "#02AF82",
          "#7CBF3F",
        ]);
        break;
      case 'theme2':
        chartColrs = ([
          "#5663A2",
          "#A1BEFC",
          "#8DE2DB",
          "#FFDE6F",
          "#FFA5A5"
        ]);
        break;
      case 'theme3':
        chartColrs = ([
          '#6F42C1',
          '#007BFF',
          '#00CCCC',
          '#0DCFA0',
          '#17A2BB'
        ]);
        break;
      case 'theme4':
        chartColrs = ([
          "#B9A6D3",
          "#1DC9B7",
          "#FD3995",
          "#F5A623",
          "#39A1F4"
        ]);
        break;
      case 'theme5':
        chartColrs = ([
          "#3266D6",
          "#4285F4",
          "#71A3F7",
          "#A0C2FA",
          "#D1E1EC"
        ]);
        break;
      case 'theme6':
        chartColrs = ([
          "#FF9800",
          "#FFCC80",
          "#FFE0B2",
          "#EF6C00",
          "#E65100"
        ]);
        break;
      default:
        break;
    }
    return chartColrs;
  }
  shuffleColors(colorsArray: string[]): string[] {
    return colorsArray.sort(() => Math.random() - 0.5);
  }
}
