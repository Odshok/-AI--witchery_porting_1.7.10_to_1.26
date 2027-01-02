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

// JEI composes these keys at runtime, including branches for rings, funnels and familiars.
const jeiFormats = {
    'witchery.jei.oven.': [
        'jar fume funnels orientation base top side filter mixed all',
        'burn remainder ticks percent', '', 'bonus row',
    ],
    'witchery.jei.distillery.': ['', 'duration', 'power'],
    'witchery.jei.spinning.': ['', 'duration', 'power'],
    'witchery.jei.kettle.': [
        'base water_fire bottle any_player cat toad owl automatic manual automatic_bottles automatic_receiver bonus_hats bonus_toad',
        'bottler bonus bonus_robe', 'power_dimension',
    ],
    'witchery.jei.cauldron.': [
        'last heat circles circle_axes circle_columns circle_otherwhere',
        'water fuel summon', 'power', 'circle_none circle_ritual circle_infernal',
    ],
    'witchery.guide.kettle.': ['anywhere spiritworld wild_bramble no_bonus'],
};
for (const [prefix, groups] of Object.entries(jeiFormats)) {
    for (const [arity, suffixes] of groups.entries()) {
        for (const suffix of suffixes.split(' ').filter(Boolean)) {
            const key = prefix + suffix;
            const expected = Array.from({ length: arity }, (_, index) => index + 1);
            for (const [locale, strings] of [['en_us', english], ['ru_ru', russian]]) {
                const value = strings[key];
                if (!value?.trim()) failures.push(`${locale}: missing JEI label ${key}`);
                else if (String(argumentsUsed(value)) !== String(expected) || value.replace(formatToken, '').includes('%')) {
                    failures.push(`${locale}: expected ${arity} JEI arguments and escaped percent signs in ${key}`);
                }
            }
        }
    }
}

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
    const configFile = file.replaceAll('\\', '/');
    const configType = configFile.endsWith('com/witcheryport/Config.java') ? 'common'
        : configFile.endsWith('com/witcheryport/client/ClientConfig.java') ? 'client' : null;
    if (configType) {
        const prefix = 'witchery.configuration.';
        const section = `section.witchery.${configType}.toml`;
        const required = ['title', section, `${section}.title`];
        for (const [, method, name] of source.matchAll(/\.(push|define(?:InRange|ListAllowEmpty)?)\("([^"]+)"/g)) {
            required.push(name, `${name}.tooltip`);
            if (method === 'push' || method === 'defineListAllowEmpty') required.push(`${name}.button`);
        }
        for (const name of required) {
            const key = prefix + name;
            if (!english[key]?.trim() || !russian[key]?.trim()) failures.push(`Config screen: missing ${key}`);
        }
    }
    for (const [, key] of source.matchAll(/\btranslatable\(\s*"([^"]+)"\s*[,)]/g)) {
        if ((key.startsWith('witchery.') || key.includes('.witchery.') || key.startsWith('tile.witcheryStatusGoddess.')) && !Object.hasOwn(english, key)) {
            failures.push(`${file}: undefined translation key ${key}`);
        }
    }
    if (file.endsWith('HerbGuidePages.java')) {
        for (const [, id] of source.matchAll(/\b(?:crop|plant|tree|page)\(\s*"([^"]+)"/g)) {
            for (const suffix of ['title', 'text']) {
                const key = `witchery.guide.herbs.${id}.${suffix}`;
                if (!Object.hasOwn(english, key) || !Object.hasOwn(russian, key)) {
                    failures.push(`${file}: undefined herbal translation key ${key}`);
                }
            }
        }
    }
    if (file.replaceAll('\\', '/').endsWith('/book/MachineGuidePages.java')) {
        for (const [, path] of source.matchAll(/\bintro\(\s*"([^"]+)"/g)) {
            for (const suffix of ['title', 'text']) {
                const key = `witchery.guide.witchery.${path.replaceAll('/', '.')}.${suffix}`;
                if (!Object.hasOwn(english, key) || !Object.hasOwn(russian, key)) {
                    failures.push(`${file}: undefined guide translation key ${key}`);
                }
            }
        }
    }
}
assert.equal(failures.length, 0, failures.join('\n'));
console.log(`Matched Russian translations and format arguments for ${Object.keys(english).length} keys.`);
