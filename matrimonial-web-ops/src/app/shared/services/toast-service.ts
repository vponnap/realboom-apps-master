// The toast service is the shared library's (the host's <rou-toast-host> renders it); this alias keeps the
// portal's existing imports working. success(message) / error(message) / info(message) are unchanged.
export { RouNotificationService as ToastService } from 'rou-shared-lib';
