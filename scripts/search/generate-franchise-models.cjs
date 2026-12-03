const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(__dirname, '../..');
const source = 'Rider_FranchiseService/src/main/resources/franchise-search-models.json';
const models = JSON.parse(fs.readFileSync(path.join(root, source), 'utf8'));
const json = JSON.stringify(models, null, 2) + '\n';
const ts = '// Generated from ' + source + '.\nexport const FRANCHISE_SEARCH_MODELS = ' + JSON.stringify(models, null, 2) + ' as const;\n';
const outputs = [
 ['Rider_SearchAPI/src/main/resources/franchise-search-models.json', json],
 ['Rider_ApiGateway/src/main/resources/franchise-search-models.json', json],
 ...['Rider_Web', 'Rider_AdminWeb'].map(app => [app + '/src/app/shared/services/franchise-search-models.ts', ts]),
];
for (const [file, content] of outputs) {
 const target = path.join(root, file);
 if (process.argv.includes('--check')) {
  if (!fs.existsSync(target) || fs.readFileSync(target, 'utf8') !== content) throw new Error(file + ' is stale');
 } else {
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, content);
 }
}
