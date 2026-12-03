import { TemplateKind } from './html-template.model';


export class searchContent {
    merchantNumber!: string;
    amountAndCurrency!: string;
    paymentMode!: string;
    transactionType!: string;
    pg!: string;
    dateAndTime!: string;
    status!: string;
    paymentDate!: string;
    ruleId!: string;
    createdOn!: string;
    statusDate!: string;
    createdBy!: string;
    //payment processor
    name!: string;
    avgticketsize!: string;
    transactions!: string;
    payments!: string;
    risk!: string;
}
export class TName {
    firstName!: string;
    lastName!: string;
    middleName!: string;
}
export class TPhoneNumber {
    countryCode!: string;
    number!: string | undefined;
}
export class TAddress {
    city!: string | undefined;
    state!: string | undefined;
    district: string | undefined;
    country!: string | undefined;
    pincode!: string | undefined;
    lines!: string | undefined;
    stateId!: string | undefined;
    stateCode!: string | undefined;
    landmark!: string | undefined;
    countryCodeNumeric!: string | undefined;
    region!: string | undefined;
    isoCountryCode: string | undefined;
    stateIdNumeric: string | undefined;
}
export class TAmount {
    value: any;
    code!: string;
}
export class ReqObjectModule1 {
    messageID!: string;
    version!: string;
    requestType!: string;
    pageNo!: any;
    pageSize!: any;
    userData!: string;
    token!: string;
    // searchQuery!:decisionMode;
    object!: decisionMode;
    sort!: TSortCard;
    downloadCSV!: boolean;
    doesInputHaveEncryptedData!: boolean
    key_Index!: string;
    updEncryptionPubVal!: string;
    fileEnum!: string;
    constructor() {
        this.object = new decisionMode()
    }
}
export class decisionMode {
    decisionModeValue!: string;
}
export class ReqObjectModule {
    messageID!: string;
    version!: string;
    requestType!: string;
    pageNo!: any;
    pageSize!: any;
    userData!: string;
    token!: string;
    searchQuery!: SearchQuery | null;
    object: any;
    sort!: TSortCard;
    downloadCSV!: boolean;
    doesInputHaveEncryptedData!: boolean
    key_Index!: string;
    updEncryptionPubVal!: string;
    fileEnum!: string;
}
export class SearchQuery {
    group!: TSearchGroup;
}

export class TSearchGroup {
    criteria1!: ANDOREnum;
    group!: Array<TSearchSubGroup>;
}

export class TSearchSubGroup {
    criteria1!: ANDOREnum;
    group!: Array<TSearchParam>;
}

export class TSearchParam {
    field!: string;
    operator!: string;
    value: any;
}

export enum ANDOREnum {
    AND,
    OR
}
export class TSortCard {
    field1!: string;
    directionField1!: string;
    field2!: string;
    directionField2!: string;
    field3!: string;
    directionField3!: string;
}
export class ErrorMessageModule {
    errorID!: string;
    errorMessage!: string;
    multipleMessage!: Array<DetailErrorModule>;
}
export class DetailErrorModule {
    fieldName!: string;
    fieldValue!: string;
    message!: string;
}
export class ResObjectModule {
    responseCode!: string;
    authorizationResponseCode!: string;
    totalCount!: number;
    token(arg0: string, token: any) {
        throw new Error('Method not implemented.');
    }
    message(message: any, arg1: string, arg2: { duration: number; panelClass: string[]; }) {
        throw new Error('Method not implemented.');
    }
    messageID!: string;
    requestType!: string;
    userData!: string;
    success!: boolean;
    errors!: Array<string>;
    detailErrors!: Array<DetailErrorModule>;
    object!: Object;
    redirectURL!: string;
    responseObject: any;
}
export class NotifObj {
    errCode!: string;
    errMessage!: string;
    errStatus!: string;
}
export class InqObjModule {
    id!: string;
}
export class TUpload {
    name!: string | null;
    fileType!: string | null;
    location!: string | null;
    title!: string | null;
    prefixFolder!: string | null;
    size!: number | null;
    modelKey!: string | null;
    retentionPolicy!: string | null;
}
export class OPSMenu {
    name!: string;
    link!: string;
}

export class ReqObjectModule2 {
    messageID!: string;
    version!: string;
    requestType!: string;
    pageNo!: any;
    pageSize!: any;
    userData!: string;
    token!: string;
    sort!: TSortCard;
    downloadCSV!: boolean;
    doesInputHaveEncryptedData!: boolean
    key_Index!: string;
    updEncryptionPubVal!: string;
    fileEnum!: string;
}

export class VisaFeeProgram {
    feeProgramId!: string;
    feeProgram!: string;
    feeDescriptor!: string;
}
export class MasterCardCabProgram {
    cabProgramId!: string;
    cabProgramDescription!: string;
    mccCodeList!: Array<string>;
}
export class SwitchSchemeProductType {
    description!: string;
    productType!: string;
}

export class SwitchResponseCode {
    description!: string;
    responseCode!: string;
    responseCodeAction!: string;
}
export class SchemeMessageType {
    isTxnAllowed!: boolean;
    authMessageTypeEnum!: string;
    // message!: string;
    // txnCntrlRef!: string;
    mti!: string;
    // trxnCode!: string;
    isDccAllowed!: boolean;
    isSingle!: any;
    // requestFormat!: string;
    // responseFormat!: string;
    processingCode!: string;
    txnSource!: string;
    // txnTimerAdhar!: string;
    // txnTimerNonAdhar!: string;
    // txnExpiry!: string;
    txnAllow!: string;
    txnExpiry!: string;
    // schemeRequestMti!: string;
}

export class CurrencyObj {
    key!: string;
    value!: string;
}
export class KeyValueObj {
    key!: string;
    value!: string;
}
export class Interchange {
    amountInterchange!: TAmount;
    authResponseCode!: string;
    cabProgram!: string;
    cabProgramId!: string;
    cardType!: string;
    cardClassEnum!: string;
    ecomIndicator!: string;
    feeDescriptor!: string;
    feeProgram!: string;
    feeProgramIndicator!: string;
    interchangeCreditTl!: string;
    interchangeDebitTl!: string;
    interchangeType!: string;
    isCardReloadable!: boolean;
    jurisdiction!: string;
    maxAmount!: TAmount;
    minAmount!: TAmount;
    percentInterchange!: number;
    posEntryCode!: string;
    posTerminalCapabilities!: string;
    processingCode!: string;
    productId!: string;
    ird!: string;
    cardProgramId!: Array<string>;
    mti!: string;
    gcmsProdId!: Array<string>;
    procCode!: string;
    cardAccMcc!: string;
    serviceCode!: string;
    posDataCode!: string;
    terminalOpsEnv!: string;
    cardHolderPresentData!: string;
    cardPresentData!: string;
    cardDataInputMode!: string;
    terminalType!: string;
    ucafCollection!: string;
    txnAmount!: TAmount;
    network!: string;
    constructor() {

    };
}
export class searchObj {
    merchantId!:string;
    productName!: string;
    databaseProvider!: string;
    mailProvider!: string;
    storageProvider!: string;
    reportFormat!: string;
    outputFileName!: string;
    fileName!: string;
    filePath!: string;
    fileStatus!: string;
    fileGeneratedDate!: string;
    fileGeneratedTime!: string;
    deliveryChannel!: string;
    deliveryStatus!: string;
    templateName!: string;
    description!: string;
    [key: string]: any;
}
export class CommonReqObject {
    page!: number;
    size!: number;
    sortField!: string;
    sortOrder!: string;
    searchAfter!: any[];
}
export class CommonGraphObject {
    graphName!: string;
    reportFrequencyEnum!: string;
}
export class CommonReqObjectVo {
    action!: string;
    autoSave!: boolean;
    key_Index!: string;
    updEncryptionPubVal!: string;
    inqEncryptionKey!: string;
    requestObject!: any;
    page!: number;
    size!: number;
    sortField!: string;
    sortOrder!: string;
    searchAfter!: any[];
    operation!: string;
    sourceCollection!: string;
    productName!: string;
    updEncryptionIndex!: string;
}
export class CommonInqReqObject {
    id!: any;
    updEncryptionIndex!: string;
}
export class ReportConfiguration {
    id!: any;
    version!: string;
    productName: string = '';
    maxAllowedHeaderCountForPdf!: number;
    maxAllowedHeaderCountForXLSX!: number;
    reportSpecifications!: Array<ReportSpecifications>;
    constructor() {
        this.reportSpecifications = new Array<ReportSpecifications>();
    }
}
export class ReportSpecifications {
    stepsCompleted!: Array<number>;
    dayofWeek!: string;
    dayOfMonth!: string;
    time!: any;
    customizedHeaderColumns: any;
    customizedHeaderColumnsMap: any;
    reportFormat!: string;
    outputFileName!: string;
    sourceCollection!: string;
    isMultiCollection!: boolean;
    sourceCollections!: Array<string>;
    multiCollectionHeaderColumns?: MultiCollectionHeaderColumns;
    multiCollectionAmountFieldName?: Record<string, string>;
    multiCollectionDateFieldName?: Record<string, string>;
    multiCollectionSensitiveColumns?: MultiCollectionHeaderColumns;
    customizedHeaderColumnsMulti: any;
    headerEnable!: boolean;
    footerEnable!: boolean;
    headerColor!: string;
    footerColour!: string;
    footerText!: string;
    reportGenType!: string;
    cronExpression: string = '';
    cronScheduleType!: string;
    deliveryChannel!: string;
    headerColumns: string[] = [];
    sensitiveColumns: string[] = [];
    amountFieldName!: string;
    dateFieldName!: string;
    dateFieldType!: string; // allows 'DATE', 'DATETIME', 'STRING'
    emailSubject!: string;
    emailRecipients!: Array<string>;
    emailCcRecipients!: Array<string>;
    reportFrequency!: reportFrequencyEnum;
    reportType!: string;
    customizedColumns!: boolean;
    paymentNetworks!: Array<string>;
    // transactionRules!: Array<any>;
    templateCode!: string;
    filtersRequired!: boolean;
    filters!: Array<SearchFilterRequest>;
    networks!: string[];
    deviceChannels!: string[];
    acquiringTypes!: string[];
    settlementTypes!: string[];
    transactionTypes!: string[];
    summaryTransactionTypes!: string[];
    relationalJoin!: boolean;
    baseCollection!: string;
    baseDateFieldName!: string;
    baseDateFieldType!: string;
    joins!: Array<JoinConfig>;
    viewName!:string;
    isViewEnabled!:boolean;
    merchantSpecific!:boolean;
    productSpecific!:boolean;
    merchantSelectionType!:string;
    merchantIds!:Array<string>;
    constructor(){
        this.joins = new Array<JoinConfig>();
        this.merchantIds = new Array<string>();
    }
}
export class JoinConfig {
    /** Collection to join (e.g., cs002) */
    fromCollection!: string;
    /** Join key in base collection (e.g., merchantNumber) */
    localField!: string;
    /** Join key in joined collection (e.g., merchantNumber) */
    foreignField!: string;
    /** Alias name for joined data in output (e.g., settlement) */
    alias!: string;
    /** Join type: LEFT (default) or INNER */
    joinType?: string;
    /** Optional: date field in joined collection for filtering */
    joinDateField?: string;
    /** Date field type in joined collection */
    joinDateFieldType?: 'STRING' | 'DATE' | 'DATETIME' | 'INSTANT';
}
export interface MultiCollectionHeaderColumns {
    [collectionCode: string]: {
        [fieldCode: string]: string;
    };
}

export class SearchFilterRequest {
    fieldName!: string;
    fieldValue!: string | number | boolean | Date | null;
    fieldType!: 'STRING' | 'INTEGER' | 'DECIMAL' | 'BOOLEAN' | 'DATE' | 'DATERANGE' | 'TIME' | 'DATETIME' | 'Date';
    fieldEndValue!: string;
    condition!: string;
    operator!: string;
    dateGroup!: boolean;
}
export class ToastMessage {
    id!: number;
    type!: 'SUCCESS' | 'ERROR' | 'INFO' | 'WARNING';
    text!: string;
    title!: string;
    autoCloseMs?: number;
}

export class HeaderConfig {
    uf1Label: string = '';
    uf2Label: string = '';
    uf3Label: string = '';
    uf4Label: string = '';
    uf5Label: string = '';
    uf6Label: string = '';
    uf1Field: string = '';
    uf2Field: string = '';
    uf3Field: string = '';
    uf4Field: string = '';
    uf5Field: string = '';
    uf6Field: string = '';
}


export enum reportFormatEnum {
    CSV = 'CSV',
    XLSX = 'XLSX',
    PDF = 'PDF',
    EXCEL = 'EXCEL'
}
export enum reportTypeEnum {
    GENERAL = 'GENERAL',
    SUMMARY = 'SUMMARY',
    DETAILED_SUMMARY = 'DETAILED_SUMMARY'
}

export enum deliveryChannelEnum {
    MAILGUN = 'MAILGUN',
    SMTP = 'SMTP',
    SFTP = 'SFTP',
    CLOUD = 'CLOUD',
    MOUNT = 'MOUNT'
}
export enum reportFrequencyEnum {
    HOURLY_4 = 'HOURLY_4',
    HOURLY_8 = 'HOURLY_8',
    HOURLY_12 = 'HOURLY_12',
    DAILY = 'DAILY',
    WEEKLY = 'WEEKLY',
    MONTHLY = 'MONTHLY',
    CUSTOM = 'CUSTOM'
}

export enum ReportGenType {
    CRON = 'CRON',
}

export enum ScheduledTypeEnum {
    HOURLY = 'HOURLY',
    WEEKLY = 'WEEKLY',
    MONTHLY = 'MONTHLY',
    CUSTOM = 'CUSTOM'
}

export enum ReportGenStatus {
    PENDING = 'PENDING',
    RUNNING = 'RUNNING',
    SUCCESS = 'SUCCESS',
    FAILED = 'FAILED'
}


export enum StorageCategoryEnum {
    CLOUD = 'CLOUD',
    MOUNT = 'MOUNT',
    SFTP = 'SFTP'
}

export enum DatabaseProvidersEnum {
    MONGO = 'MONGO',
    DREMIO = 'DREMIO'
}

export enum MailProvidersEnum {
    SMTP = 'SMTP',
    MAILGUN = 'MAILGUN'
}
export enum CloudVendorEnum {
    AWS_S3 = 'AWS_S3',
    AZURE_BLOB = 'AZURE_BLOB',
    GCP_GCS = 'GCP_GCS',
    ORACLE_OCI = 'ORACLE_OCI',
    IBM_COS = 'IBM_COS',
    WASABI = 'WASABI',
    BACKBLAZE_B2 = 'BACKBLAZE_B2',
    DIGITALOCEAN_SPACES = 'DIGITALOCEAN_SPACES',
    ALIBABA_OSS = 'ALIBABA_OSS'
}


export class SystemConfig {
    id!: string;
    description!: string;
    productName!: string;                      // Product Name
    sourceCollections!: string;               // Collection Names for the Particular Product
    storageProvider!: Array<StorageCategoryEnum>;
    databaseProvider!: DatabaseProvidersEnum;
    fileStorageInfo!: Array<FileStorageInfo>; // AWS S3 Bucket Configuration
    sftpConfig!: SFTPConfig;                  // SFTP Configuration Setup
    mailProvider!: MailProvidersEnum;
    mailConfig!: MailConfig;            // Email Configuration Setup
    provider!: string;
    databaseConfig!: DatabaseConfig;
    aesKey!: string;
    stepsCompleted!: number;
    collectionsFieldMetadataLoaded!: boolean;
    databaseConnectionVerified!: boolean;
    sftpConnectionVerified!: boolean;
    cloudConnectionVerified!: boolean;
    smtpConnectionVerified!: boolean;
    mailgunConnectionVerified!: boolean;
    reportType!: Array<string>;
    reportFormat!: Array<string>;
    businessTimeZone!: string;
    maxAllowedHeaderCountForPdf!: number;
    maxAllowedRowCountForPdf!: number;
    maxAllowedHeaderCountForXLSX!: number;
    maxAllowedRowCountForXLSX!: number;
    reportScope!:string;
    merchantConfigEndpoint!:string;
    authToken!:string;
    // Email Configuration Setup
    constructor() {
        this.mailConfig = new MailConfig();
        this.fileStorageInfo = new Array<FileStorageInfo>();
        this.sftpConfig = new SFTPConfig();
        this.databaseConfig = new DatabaseConfig();
    }
}

export class SFTPConfig {
    host!: string;
    port!: string;
    username!: string;
    password!: string;
    remoteDirectory!: string;
}

export class MailConfig {
    provider!: string;
    host!: string;
    port!: number;
    username!: string;
    password?: string;
    auth?: boolean;
    startTls?: boolean;
    ssl?: boolean;
    url?: string;
    fromEmail?: string;
}



export class FileStorageInfo {
    provider!: string;
    storageProvider!: StorageCategoryEnum;  // CLOUD, MOUNT, SFTP
    cloudVendorProvider?: CloudVendorEnum;  // e.g., AWS_S3

    // --- S3 ---
    region?: string;
    accessKeyId?: string;
    secretKey?: string;
    bucketName?: string;
    bucketPath?: string;

    // --- Azure Blob ---
    azureAccountName?: string;
    azureAccountKey?: string;
    azureContainer?: string;

    // --- GCP GCS ---
    gcpProjectId?: string;
    gcpServiceAccountJson?: string;
    gcsBucket?: string;

    // --- Mount ---
    mountPath?: string;

    // --- SFTP ---
    sftpHost?: string;
    sftpPort?: number;
    sftpUser?: string;
    sftpPassword?: string;
    remoteDir?: string;
}


export class DatabaseConfig {
    databaseUri!: string;                    // Required
    keyStorePassword?: string;
    pemPrivateKey!: ReportsMetadata;
    pemCertificate!: ReportsMetadata;
    collectionFieldMetadata!: ReportsMetadata;
    dremioDatabaseUri!: string;
    username!: string;
    password!: string;
    useEncryption!: boolean;
    source!: string;
    databaseProvider!: string;
    catalogName!:string;
}



export class ReportsMetadata {
    id!: string;
    fileName!: string;
    filePath!: string;
    fileType!: string;
    size?: number;
    uploadDate?: Date;
    productName!: string;
    deliveryChannel!: string;
    fileStorageChannel!: string;
}

export class ReportJobLog {
    id!: string;
    productName!: string;
    fileName!: string;
    filePath!: string;
    reportFormat!: string;
    fileStorageChannel!: string;
    deliveryChannel!: string;
    fileStatus!: string;
    processingStatus!: string;
    deliveryStatus!: string;
    fileGeneratedDate!: string;
    fileGeneratedTime!: string;
    executionEndTime!: string;
    totalExecutionDurationMs!: number;
    totalRecordsProcessed!: number;
    fileSizeBytes!: number;
    attemptCount!: number;
    maxRetries!: number;
    retryable!: boolean;
    triggeredBy!: string;
    executionSteps!: ExecutionStep[];
    executionContext!: ExecutionContext;
    reportCode!: string;
    reportVersion!: number;
    templateCode!: string;
    tps!: number;
    recordsProcessed!: number;
    notificationSent!: boolean;
}

export class ExecutionStep {
    stage!: string;
    status!: 'COMPLETED' | 'IN_PROGRESS' | 'FAILED';
    startTime!: string;
    endTime!: string | null;
    durationMs!: number | null;
    recordsProcessed!: number | null;
    bytesProcessed!: number | null;
    deliveryChannel!: string | null;
    storageChannel!: string | null;
    remotePath!: string | null;
    executedBy!: string;
    threadName!: string;
    nodeName!: string | null;
    message!: string | null;
    errorReason!: string | null;
    retryAttempt!: number | null;
    attemptNumber!: number | null;
    failureReason!: string | null;
}

export class ExecutionContext {
    reportVersion!: number;
    reportCode!: string;
    filters!: any[];
}


export type ToastType = 'SUCCESS' | 'ERROR' | 'INFO' | 'WARNING';

export interface ProToast {
    id: string | number;
    type: ToastType;
    text: string;
    title?: string;
    autoCloseMs?: number;   // if set, will auto-dismiss
}
export class RSAEncrptedVO {
    email!: string;
    password!: string;
    mobileNumber!: string;
    acquirerID!: string;
    key_index!: string;
    privateKey!: string;
    publicKey!: string;
}
export class RSAPublicKeyVO {
    pub_algo!: string;
    pub_format!: string;
    pub_val!: string;
    key_index!: string;
    pri_val!: string;
}
export class customeFieldConfig {
    id!: string;
    productName!: string;
    customFieldConfigData!: Array<CustomFieldMappingData>;
}
export class CustomFieldMappingData {
    sourceCollection!: string;
    // fields!: Map<string, string>;
    fields: FieldMeta[];
    active!: boolean;
    constructor() {
        // this.fields = new Map<string, string>();
        this.fields = new Array<FieldMeta>();
    }
}
export class FieldMeta {
    fieldName!: string;
    headerName!: string;
    dataType!: string;
    sensitive!: boolean;
    filterable!: boolean;
}

export class StorageProvider {
    key!: string;
    title!: string;
    subtitle!: string;
    icon!: string;
    colorClass!: string;
}


export interface ToastData {
    type: 'success' | 'error';
    title: string;
    message: string;
    id: number;
}

export interface FieldRow {
    keyValue: string;
    displayValue: string;
}

export interface CollectionGroup {
    collection: string;
    data: FieldRow[];
}


export class ReportTemplate {
    active!: boolean;
    version!: number;
    templateCode!: string;
    templateName!: string;
    description!: string;
    id!: string;
    reportFormat!: string;
    productName!: string;

    // ===== PDF Specifications =====
    paperSize!: string;
    orientation!: string;
    fontFamily!: string;
    fontSize!: number;
    logoAsset!: ReportsMetadata;
    headerText!: string;
    showGeneratedDate!: boolean;
    showPageNumber!: boolean;
    watermarkText!: string;
    titleFontSize!: number;
    headerFontSize!: number;
    bodyFontSize!: number;
    footerText!: string;
    rowStriping!: boolean;
    headerBgColor!: string;
    borderColor!: string;
    rowStripColor!: string;
    showSummary!: boolean;

    // ===== XLS Specifications =====
    xlsheaderBgColor!: string;
    borderStyle!: string;
    xlsHeaderFontSize!: number;
    xlsHeaderFontFamily!: string;
    xlsBodyFontSize!: number;
    xlsBodyFontFamily!: string;
    sheetName!: string;
    // title!: string;
    // subtitle!: string;
    freezeHeaderRow!: boolean;
    autoFitColumns!: boolean;
    wrapText!: boolean;
    cellBorder!: boolean;
    headerBold!: boolean;

    // ===== HTML templates (templateKind HTML; old rows are STYLE) =====
    templateKind?: TemplateKind;
    htmlBody?: string;
    htmlBodySha256?: string;
    htmlBodyBytes?: number;
    htmlWarnings?: string[];
    renderTimeZone?: string;
}

export class DeliveryOption {
    key!: string;
    type!: string;
    icon!: string;
    title!: string;
    desc!: string;
}
export class reportFormats {
    key!: string;
    icon!: string;
    title!: string;
    subtitle!: string;
}

export class HeaderOption {
    key!: string;
    value!: string
}

export class ApiResponse<T> {
    success!: boolean;
    message?: string;
    responseObject!: T;
    statusCode!: number;
    timestamp!: string;
}


export class AuditLogEntry {
    id!: string;
    userId?: string;
    action?: string;
    resource?: string;
    timestamp?: string | Date;
    ip?: string;
    collectionId?: string;
    objectClass?: string;
    isSuccess?: boolean;
    loggedDateTime?: string | Date;
    trace?: TraceInfo;
    requestBody?: string | null;
    responseBody?: string | null;
    constructor() {
        this.trace = new TraceInfo();
    }
}

export class TraceInfo {
    method?: string;
    uri?: string;
    status?: number | null;
    principal?: string;
    timeTaken?: number;
    requestHeaders?: Record<string, string[]>;
    responseHeaders?: Record<string, string[]>;
}


export interface FilterCondition {
    field: string;
    operator: string;
    value: any;
}

export interface SearchGroup {
    criteria1: number;
    group: FilterCondition[];
    nestedPath?: string;
}

export interface JobAcceptedResponse {
    jobId: string;
    status: string;
    message: string;
}

export interface SearchRequest {
    query: string;
    page: number;
    size: number;
}

export interface SearchResult {
    moduleName: string;
    refCollection: string;
    refId: string;
    title: string;
    subtitle: string;
    highlights: any;
}

export interface SearchResponse {
    total: number;
    page: number;
    size: number;
    results: SearchResult[];
}

export interface AppNotification {
    id: string;
    userId: string;
    title: string;
    message: string;
    module: string;
    type: string;
    read: boolean;
    createdAt: string;
}

export interface GlobalAppNotification {
    message: string;
    timestamp: string;
    documentName?: string;
    sender?: string;
}

export interface ChatMessage {
    id: string;
    text: string;
    sender: 'user' | 'bot';
    timestamp: Date;
    edited?: any;
    type?: 'TEXT' | 'SUGGESTIONS';
    suggestions?: SuggestionItem[];
}
export interface SuggestionItem {
    label: string;
    selected: boolean;
    action?: 'analyze' | 'select' | 'chat';
    questionIndex:any;
}
export interface ChatContext {
    tableId: string;
    row?: any;
    rowIndex?: number;
    mode?: 'ROW' | 'TABLE';
}