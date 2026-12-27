import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';

const lang = new URL('../witchery-neoforge-26.2/src/main/resources/assets/witchery/lang/', import.meta.url);
const java = new URL('../witchery-neoforge-26.2/src/main/java/', import.meta.url);
const failures = [];
const formatToken = /%%|%(?:(\d+)\$)?s/g;

function readLocale(file) {
    const source = readFileSync(new URL(file, lang), 'utf8');
    const keys = new Set();
    for (const match of source.matchAll(/("(?:[^"\\]|\\.)*")\s*:/g)) {
        const key = JSON.parse(match[1]);
        if (keys.has(key)) failures.push(`${file}: duplicate key ${key}`);
        keys.add(key);
    }
    return JSON.parse(source);
}

// Minecraft uses sequential %s or explicitly numbered %N$s arguments, and %% for a literal percent.
function argumentsUsed(value) {
    let next = 1;
    return [...value.matchAll(formatToken)]
        .filter(([token]) => token !== '%%')
        .map(([, index]) => index ? Number(index) : next++)
        .sort((a, b) => a - b);
}

const english = readLocale('en_us.json');
const russian = readLocale('ru_ru.json');
for (const [key, original] of Object.entries(english)) {
    const translated = russian[key];
    if (typeof translated !== 'string' || !translated.trim()) {
        failures.push(`${key}: missing Russian text`);
        continue;
    }
    if (/\p{L}/u.test(original.replace(formatToken, '')) && !/\p{Script=Cyrillic}/u.test(translated)) {
        failures.push(`${key}: no Russian text`);
    }
    if (String(argumentsUsed(original)) !== String(argumentsUsed(translated))) {
        failures.push(`${key}: incompatible format arguments`);
    }
}
for (const file of readdirSync(java, { recursive: true }).filter(name => name.endsWith('.java'))) {
    const source = readFileSync(new URL(file.replaceAll('\\', '/'), java), 'utf8');
    for (const [, key] of source.matchAll(/\btranslatable\(\s*"([^"]+)"\s*[,)]/g)) {
        if ((key.startsWith('witchery.') || key.includes('.witchery.') || key.startsWith('tile.witcheryStatusGoddess.')) && !Object.hasOwn(english, key)) {
            failures.push(`${file}: undefined translation key ${key}`);
        }
    }
}
assert.equal(failures.length, 0, failures.join('\n'));
console.log(`Matched Russian translations and format arguments for ${Object.keys(english).length} keys.`);
