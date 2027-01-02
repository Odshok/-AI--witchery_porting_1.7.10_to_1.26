import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';

const source = new URL('../witchery-neoforge-26.2/src/main/', import.meta.url);
const assets = new URL('resources/assets/', source);
const failures = [];
const catalogs = new Map();
const files = new Set();
const checkedFiles = new Map();
const resolved = new Set();
const resolving = new Set();
const namespacePattern = /^[a-z0-9_.-]+$/;
const pathPattern = /^[a-z0-9_./-]+$/;

for (const namespace of readdirSync(assets, { withFileTypes: true }).filter(entry => entry.isDirectory())) {
    const root = new URL(`${namespace.name}/`, assets);
    if (readdirSync(root).includes('sounds.json')) {
        catalogs.set(namespace.name, JSON.parse(readFileSync(new URL('sounds.json', root), 'utf8')));
    }
    for (const relativePath of readdirSync(root, { recursive: true })) {
        const path = relativePath.replaceAll('\\', '/');
        if (path.startsWith('sounds/') && path.endsWith('.ogg')) files.add(`${namespace.name}/${path}`);
    }
}

function splitId(id, defaultNamespace) {
    const parts = id.split(':');
    const [namespace, path] = parts.length === 1 ? [defaultNamespace, id] : parts;
    if (parts.length > 2 || !namespacePattern.test(namespace) || !pathPattern.test(path)
            || path.split('/').some(part => part === '' || part === '.' || part === '..')) {
        throw new Error(`Invalid resource ID ${id}`);
    }
    return [namespace, path];
}

function checkOgg(namespace, path) {
    const file = `${namespace}/sounds/${path}.ogg`;
    if (!files.has(file)) throw new Error(`Missing exact-case OGG path ${file}`);
    if (checkedFiles.has(file)) return;
    const data = readFileSync(new URL(file, assets));
    let offset = 0;
    let flags = 0;
    let channels;
    while (offset < data.length) {
        if (offset + 27 > data.length || data.toString('ascii', offset, offset + 4) !== 'OggS' || data[offset + 4] !== 0) {
            throw new Error(`Invalid Ogg page in ${file} at byte ${offset}`);
        }
        flags = data[offset + 5];
        const segments = data[offset + 26];
        const payload = offset + 27 + segments;
        if (payload > data.length) throw new Error(`Truncated Ogg segment table in ${file}`);
        let next = payload;
        for (let segment = offset + 27; segment < payload; segment++) next += data[segment];
        if (next > data.length) throw new Error(`Truncated Ogg page in ${file}`);
        if (offset === 0) {
            if (!(flags & 2) || next - payload < 30 || data[payload] !== 1
                    || data.toString('ascii', payload + 1, payload + 7) !== 'vorbis'
                    || data.readUInt32LE(payload + 7) !== 0 || !data.readUInt32LE(payload + 12)) {
                throw new Error(`Missing Vorbis identification packet in ${file}`);
            }
            channels = data[payload + 11];
            if (channels !== 1 && channels !== 2) throw new Error(`Unsupported channel count in ${file}: ${channels}`);
        }
        offset = next;
    }
    if (!channels || !(flags & 4)) throw new Error(`Incomplete Ogg stream in ${file}`);
    checkedFiles.set(file, channels);
}

function resolveEvent(namespace, path) {
    const key = `${namespace}:${path}`;
    if (resolved.has(key)) return;
    if (resolving.has(key)) throw new Error(`Sound-event cycle: ${[...resolving, key].join(' -> ')}`);
    const entry = catalogs.get(namespace)?.[path];
    if (!Array.isArray(entry?.sounds) || entry.sounds.length === 0) throw new Error(`Missing or empty sound event ${key}`);
    resolving.add(key);
    try {
        for (const variant of entry.sounds) {
            const name = typeof variant === 'string' ? variant : variant?.name;
            const type = typeof variant === 'string' ? 'file' : variant?.type ?? 'file';
            if (typeof name !== 'string') throw new Error(`Invalid sound variant in ${key}`);
            // Unqualified names are in the minecraft namespace, as in Identifier.parse.
            const [targetNamespace, targetPath] = splitId(name, 'minecraft');
            if (type === 'file') checkOgg(targetNamespace, targetPath);
            else if (type === 'event') resolveEvent(targetNamespace, targetPath);
            else throw new Error(`Unsupported variant type ${type} in ${key}`);
        }
        resolved.add(key);
    } finally {
        resolving.delete(key);
    }
}

const locales = ['en_us', 'ru_ru'].map(locale => [locale,
    JSON.parse(readFileSync(new URL(`witchery/lang/${locale}.json`, assets), 'utf8'))]);
for (const [namespace, catalog] of catalogs) {
    for (const [path, entry] of Object.entries(catalog)) {
        try {
            splitId(`${namespace}:${path}`, namespace);
            resolveEvent(namespace, path);
        } catch (error) {
            failures.push(`${namespace}:${path}: ${error.message}`);
        }
        if (entry?.subtitle !== undefined) {
            for (const [locale, translations] of locales) {
                if (typeof entry.subtitle !== 'string' || typeof translations[entry.subtitle] !== 'string'
                        || !translations[entry.subtitle].trim()) {
                    failures.push(`${namespace}:${path}: missing subtitle ${entry.subtitle} in ${locale}`);
                }
            }
        }
    }
}

const java = new URL('java/', source);
const boundEvents = new Set();
for (const file of readdirSync(java, { recursive: true }).filter(path => path.endsWith('.java'))) {
    const code = readFileSync(new URL(file.replaceAll('\\', '/'), java), 'utf8');
    const literalSound = /(?:create(?:Variable|Fixed)RangeEvent\(\s*(?:[\w.]+\.)?Identifier\.(?:fromNamespaceAndPath\(\s*(?:"witchery"|[\w.]*Witchery\.MODID)\s*,\s*"([^"]+)"|parse\(\s*"witchery:([^"]+)")|\b(?:sound|event)\(\s*"((?:mob|random)\.[^"]+)")/g;
    for (const [, direct, qualified, helper] of code.matchAll(literalSound)) {
        const path = direct ?? qualified ?? helper;
        boundEvents.add(path);
        if (!Object.hasOwn(catalogs.get('witchery') ?? {}, path)) failures.push(`${file}: missing sound event witchery:${path}`);
    }
}

assert.equal(failures.length, 0, [...new Set(failures)].join('\n'));
assert.ok(resolved.size >= 64, `Expected at least the 64 baseline sound events, got ${resolved.size}`);
const monoCount = [...checkedFiles.values()].filter(channels => channels === 1).length;
console.log(`Witchery: resolved ${resolved.size} events and ${checkedFiles.size} Vorbis files (${monoCount} mono), checked ${boundEvents.size} Java sound IDs and EN/RU subtitles.`);
