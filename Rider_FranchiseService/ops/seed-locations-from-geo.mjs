#!/usr/bin/env node
// Turns the static geography shipped with Rider_Web (assets/geo) into the CSV the locations import reads
// (POST /api/v1/franchise/locations/imports, columns: country_code,type,code,name,parent_type,parent_code,active).
//
//   node ops/seed-locations-from-geo.mjs --countries IN --out build/locations-IN.csv
//   node ops/seed-locations-from-geo.mjs --countries IN,US --chunk 5000 --out build/locations      (writes locations-001.csv, -002.csv, ...)
//
// Options
//   --geo <dir>        the geo folder (default ../Rider_Web/src/assets/geo, relative to the service folder)
//   --countries <list> comma separated ISO country codes (default IN)
//   --out <file>       where to write; without it the CSV goes to standard output. With --chunk the value is a file name prefix.
//   --chunk <n>        split into files of at most n data rows (the import accepts at most 5000 per request). Parents always come
//                      before their children, so load the files in numeric order.
//
// What is produced: every first-level subdivision of the country as a STATE (code = its ISO 3166-2 subdivision code) and every
// district of the district files as a DISTRICT under its state, coded "<state code>-<district code>" because district codes repeat
// between states. Cities, municipalities, towns, wards, mandals and villages are NOT in these files: load them from your own
// source (see ops/sample-locations-urban.csv for the format). Importing is idempotent: running the same file again changes nothing.
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const HEADER = 'country_code,type,code,name,parent_type,parent_code,active';

/** One CSV value, quoted when it holds a comma, a quote or a line break. */
export function csvValue(value) {
  const text = String(value ?? '');
  return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
}

/** The import rows (arrays of seven values) for one country, states first, then districts in state order. */
export function rowsFor(country, subdivisions, districts) {
  const rows = [];
  const states = subdivisions[country] ?? [];
  for (const [code, name] of states) {
    rows.push([country, 'STATE', code, name, '', '', 'true']);
  }
  const known = new Set(states.map(([code]) => code));
  for (const stateCode of Object.keys(districts ?? {}).sort()) {
    if (!known.has(stateCode)) {
      continue; // a district file entry for a state that is not in the subdivisions file cannot be placed
    }
    for (const [code, name] of districts[stateCode]) {
      rows.push([country, 'DISTRICT', `${stateCode}-${code}`, name, 'STATE', stateCode, 'true']);
    }
  }
  return rows;
}

export function toCsv(rows) {
  return [HEADER, ...rows.map((row) => row.map(csvValue).join(','))].join('\n') + '\n';
}

function readJson(path) {
  return JSON.parse(readFileSync(path, 'utf8'));
}

function parseArgs(argv) {
  const options = { countries: ['IN'], chunk: 0 };
  for (let i = 0; i < argv.length; i += 2) {
    const flag = argv[i];
    const value = argv[i + 1];
    if (value === undefined) {
      throw new Error(`Missing value for ${flag}`);
    }
    if (flag === '--geo') options.geo = resolve(value);
    else if (flag === '--countries') options.countries = value.split(',').map((c) => c.trim().toUpperCase()).filter(Boolean);
    else if (flag === '--out') options.out = value;
    else if (flag === '--chunk') options.chunk = Number.parseInt(value, 10);
    else throw new Error(`Unknown option ${flag}`);
  }
  if (!Number.isInteger(options.chunk) || options.chunk < 0) {
    throw new Error('--chunk must be a positive whole number');
  }
  if (options.chunk > 5000) {
    throw new Error('--chunk cannot be more than 5000: the import accepts at most 5000 rows per request');
  }
  if (options.chunk > 0 && !options.out) {
    throw new Error('--chunk needs --out (a file name prefix)');
  }
  return options;
}

export function run(argv) {
  const options = parseArgs(argv);
  const here = dirname(fileURLToPath(import.meta.url));
  const geo = options.geo ?? resolve(here, '..', '..', 'Rider_Web', 'src', 'assets', 'geo');
  const subdivisionsFile = join(geo, 'subdivisions.json');
  if (!existsSync(subdivisionsFile)) {
    throw new Error(`Cannot find ${subdivisionsFile}; pass --geo <folder with subdivisions.json and districts/>`);
  }
  const subdivisions = readJson(subdivisionsFile);
  const rows = [];
  for (const country of options.countries) {
    if (!subdivisions[country]) {
      throw new Error(`No subdivisions for country ${country} in ${subdivisionsFile}`);
    }
    const districtFile = join(geo, 'districts', `${country}.json`);
    rows.push(...rowsFor(country, subdivisions, existsSync(districtFile) ? readJson(districtFile) : {}));
  }
  if (options.chunk > 0) {
    const files = [];
    for (let start = 0, n = 1; start < rows.length; start += options.chunk, n += 1) {
      const file = `${options.out}-${String(n).padStart(3, '0')}.csv`;
      writeFileSync(file, toCsv(rows.slice(start, start + options.chunk)));
      files.push(file);
    }
    return { rows: rows.length, files };
  }
  const csv = toCsv(rows);
  if (options.out) {
    writeFileSync(options.out, csv);
  } else {
    process.stdout.write(csv);
  }
  return { rows: rows.length, files: options.out ? [options.out] : [] };
}

if (process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1])) {
  try {
    const result = run(process.argv.slice(2));
    if (result.files.length > 0) {
      console.error(`${result.rows} rows written to ${result.files.join(', ')}`);
    }
  } catch (error) {
    console.error(error.message);
    process.exit(1);
  }
}
