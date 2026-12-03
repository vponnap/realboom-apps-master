import { initFederation } from '@angular-architects/native-federation-v4';

initFederation({ 'railcab-ims': './remoteEntry.json' })
  .catch(err => console.error(err))
  .then(_ => import('./bootstrap'))
  .catch(err => console.error(err));
