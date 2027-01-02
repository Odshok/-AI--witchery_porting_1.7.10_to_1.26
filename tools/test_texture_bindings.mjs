import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const project = fileURLToPath(new URL('../witchery-neoforge-26.2/', import.meta.url));
const assets = path.join(project, 'src/main/resources/assets/witchery');
const java = path.join(project, 'src/main/java/com/witcheryport');
const failures = new Set();
const pngHeader = Buffer.from('89504e470d0a1a0a', 'hex');

function files(root, extension) {
    return readdirSync(root, { recursive: true }).filter(name => name.endsWith(extension))
        .map(name => name.replaceAll('\\', '/'));
}

function readJson(name) {
    return JSON.parse(readFileSync(path.join(assets, name), 'utf8').replace(/^\uFEFF/, ''));
}

function ownPath(id) {
    return typeof id === 'string' && id.startsWith('witchery:') ? id.slice('witchery:'.length) : undefined;
}

function checkPng(file, source) {
    const target = path.join(assets, file);
    if (!pngs.has(file) || !readFileSync(target).subarray(0, 8).equals(pngHeader)) {
        failures.add(`${source}: missing or invalid PNG ${file}`);
    }
}

const pngs = new Set(files(path.join(assets, 'textures'), '.png').map(name => `textures/${name}`));
const modelFiles = files(path.join(assets, 'models'), '.json');
const models = new Map(modelFiles.map(file => [file.slice(0, -5), readJson(`models/${file}`)]));

function effectiveTextures(modelId, source) {
    const chain = [];
    const seen = new Set();
    let id = ownPath(modelId);
    while (id !== undefined) {
        if (seen.has(id) || !models.has(id)) {
            failures.add(`${source}: missing or circular model ${id}`);
            break;
        }
        seen.add(id);
        const model = models.get(id);
        chain.unshift(model.textures ?? {});
        id = ownPath(model.parent);
    }
    return Object.assign({}, ...chain);
}

function checkModel(modelId, source, allowTaglock = false) {
    const textures = effectiveTextures(modelId, source);
    for (const [slot, reference] of Object.entries(textures)) {
        let value = reference;
        const visited = new Set([slot]);
        while (typeof value === 'string' && value.startsWith('#')) {
            const key = value.slice(1);
            if (visited.has(key)) {
                failures.add(`${source}: circular texture alias ${value}`);
                break;
            }
            visited.add(key);
            value = textures[key];
        }
        const texture = ownPath(value);
        if (!texture) continue;
        checkPng(`textures/${texture}.png`, source);
        if ((texture === 'item/taglockkit' || texture === 'item/taglockkit.full') && !allowTaglock) {
            failures.add(`${source}: ${modelId} uses the taglock kit texture`);
        }
    }
}

function modelReferences(value, visit) {
    if (!value || typeof value !== 'object') return;
    if (typeof value.model === 'string') visit(value.model);
    for (const child of Object.values(value)) modelReferences(child, visit);
}

for (const [id, model] of models) {
    checkModel(`witchery:${id}`, `models/${id}.json`, id === 'item/taglockkit' || id === 'item/taglockkit_full');
    if (/^block\/(?:silvervat_(?:dust_\d+|liquid|spout)|bloodcrucible_fill_\d+)$/.test(id)) {
        const textures = effectiveTextures(`witchery:${id}`, id);
        const usedMaterial = textures.all ?? textures.liquid ?? textures.blood;
        const particle = textures.particle?.startsWith('#') ? textures[textures.particle.slice(1)] : textures.particle;
        if (!usedMaterial || particle !== usedMaterial) {
            failures.add(`${id}: the overlay needs its material as a particle texture`);
        }
    }
    for (const [index, element] of (model.elements ?? []).entries()) {
        for (const endpoint of ['from', 'to']) {
            const vector = element[endpoint];
            if (!Array.isArray(vector) || vector.length !== 3 || !vector.every(Number.isFinite)) {
                failures.add(`models/${id}.json: element ${index + 1} needs three coordinates in ${endpoint}`);
            }
        }
    }
}
for (const folder of ['items', 'blockstates']) {
    for (const name of files(path.join(assets, folder), '.json')) {
        const file = `${folder}/${name}`;
        modelReferences(readJson(file), modelId => checkModel(modelId, file, file === 'items/taglockkit.json'));
    }
}

for (const name of files(path.join(assets, 'equipment'), '.json')) {
    const file = `equipment/${name}`;
    for (const [type, layers] of Object.entries(readJson(file).layers)) {
        for (const layer of layers) {
            const texture = ownPath(layer.texture);
            if (texture) checkPng(`textures/entity/equipment/${type}/${texture}.png`, file);
        }
    }
}

for (const name of files(path.join(java, 'client'), '.java')) {
    const source = readFileSync(path.join(java, 'client', name), 'utf8');
    for (const match of source.matchAll(/fromNamespaceAndPath\(Witchery\.MODID, "(textures\/[a-z0-9_/.-]+\.png)"\)/g)) {
        checkPng(match[1], name);
    }
    if (source.includes('"textures/entity/" + name + ".png"')) {
        for (const match of source.matchAll(/\btexture\("([a-z0-9_]+)"\)/g)) {
            checkPng(`textures/entity/${match[1]}.png`, name);
        }
        for (const line of source.split('\n')) {
            if (!line.includes('registerEntityRenderer(')) continue;
            const match = line.match(/, "([a-z0-9_]+)", \d+(?:\.\d+)?F\b/);
            if (match) checkPng(`textures/entity/${match[1]}.png`, name);
        }
    }
}

for (const [family, count] of [['covenwitch', 5], ['witchhunter', 3]]) {
    for (let i = 1; i <= count; i++) checkPng(`textures/entity/${family}${i}.png`, `${family} skins`);
}

// The generator's table preserves the original setEgg values, independently of the generated resources.
const eggSource = readFileSync(new URL('./gen_spawn_eggs.pl', import.meta.url), 'utf8');
const expectedEggs = [...eggSource.matchAll(/^\s*\['([a-z]+)', (\d+), (\d+), '([^']+)'\],/gm)];
const eggFiles = files(path.join(assets, 'items'), '_spawn_egg.json');
const expectedEggFiles = new Set(expectedEggs.map(([, mob]) => `${mob}_spawn_egg.json`));
if (expectedEggs.length !== 32 || expectedEggFiles.size !== 32 ||
    eggFiles.length !== 32 || eggFiles.some(file => !expectedEggFiles.has(file))) {
    failures.add('spawn eggs: expected exactly the original 32 item definitions');
}
const eggModel = models.get('item/template_spawn_egg');
const eggLayers = ['witchery:item/spawn_egg', 'witchery:item/spawn_egg_overlay'];
if (eggModel?.parent !== 'minecraft:item/generated' || Object.keys(eggModel.textures ?? {}).length !== eggLayers.length ||
    eggLayers.some((texture, index) => eggModel.textures[`layer${index}`] !== texture)) {
    failures.add('spawn eggs: the generated model must render the egg base below the spot overlay');
}
const eggImages = eggLayers.map(texture => {
    const file = `textures/${ownPath(texture)}.png`;
    checkPng(file, 'spawn eggs');
    return pngs.has(file) ? readFileSync(path.join(assets, file)) : Buffer.alloc(0);
});
if (eggImages.some(png => png.length < 26 || png.readUInt32BE(16) !== 16 || png.readUInt32BE(20) !== 16) ||
    eggImages[0].equals(eggImages[1])) {
    failures.add('spawn eggs: expected two distinct 16 × 16 PNG layers');
}
const english = readJson('lang/en_us.json');
const russian = readJson('lang/ru_ru.json');
for (const [, mob, base, spots, russianName] of expectedEggs) {
    const file = `items/${mob}_spawn_egg.json`;
    if (!eggFiles.includes(`${mob}_spawn_egg.json`)) continue;
    const model = readJson(file).model;
    const colors = [base, spots].map(rgb => 0xff000000 | (Number(rgb) & 0x00ffffff));
    if (model?.type !== 'minecraft:model' || model.model !== 'witchery:item/template_spawn_egg' ||
        model.tints?.length !== colors.length || colors.some((color, i) =>
            model.tints[i]?.type !== 'minecraft:constant' || model.tints[i]?.value !== color)) {
        failures.add(`${file}: expected opaque original base and spot colors in that order`);
    }
    const key = `item.witchery.${mob}_spawn_egg`;
    if (!english[`entity.witchery.${mob}`] || english[key] !== `${english[`entity.witchery.${mob}`]} Spawn Egg` ||
        russian[key] !== `Яйцо призыва: ${russianName}`) {
        failures.add(`${file}: expected the existing English and Russian egg names`);
    }
}

const fluids = readFileSync(path.join(java, 'registry/WitcheryFluids.java'), 'utf8');
for (const match of fluids.matchAll(/new Def\("[^"\n]+", "[^"\n]+", (?:"[^"\n]+"|null), "([a-z_]+)"\)/g)) {
    for (const suffix of ['still', 'flow']) checkPng(`textures/block/${match[1]}_${suffix}.png`, 'WitcheryFluidModels');
}

const legacyEffects = readFileSync(path.join(java, 'registry/LegacyContent.java'), 'utf8');
const effectIcons = ['soaring', ...Array.from(legacyEffects.matchAll(/"potion\.([a-z]+)"/g), match => match[1])];
for (const effect of effectIcons) {
    const file = `textures/mob_effect/${effect}.png`;
    checkPng(file, 'status effects');
    if (pngs.has(file)) {
        const png = readFileSync(path.join(assets, file));
        const size = effect === 'soaring' ? 16 : 18;
        if (png.length < 24 || png.readUInt32BE(16) !== size || png.readUInt32BE(20) !== size) {
            failures.add(`status effects: expected a ${size} × ${size} icon for ${effect}`);
        }
    }
}

const gasImage = readFileSync(path.join(assets, 'textures/block/brewgas.png'));
const gasAnimation = readJson('textures/block/brewgas.png.mcmeta').animation;
const gasFrameSize = gasImage.readUInt32BE(16);
const gasFrameCount = gasImage.readUInt32BE(20) / gasFrameSize;
if (gasAnimation.width !== gasFrameSize || gasAnimation.height !== gasFrameSize ||
    gasAnimation.frames.length !== gasFrameCount ||
    gasAnimation.frames.some((frame, index) => frame !== gasFrameCount - 1 - index)) {
    failures.add('brewgas: animation must play all square frames in the legacy reverse order');
}

const taglock = readJson('items/taglockkit.json').model;
if (taglock.property !== 'minecraft:has_component' || taglock.component !== 'witchery:bound_entity' ||
    effectiveTextures(taglock.on_true?.model, 'bound taglock').layer0 !== 'witchery:item/taglockkit.full' ||
    effectiveTextures(taglock.on_false?.model, 'empty taglock').layer0 !== 'witchery:item/taglockkit') {
    failures.add('taglockkit: bound and empty stacks must use their respective original icons');
}

for (const [item, expected] of Object.entries({
    bookbiomes2: 'witchery:item/biomebook2',
    cauldronbook: 'witchery:item/bookcauldron',
    ingredient: 'witchery:item/ingredient.candelabra',
    seedsmindrake: 'witchery:item/ingredient.mindrakebulb',
    vampirebook: 'witchery:item/vbook',
})) {
    const definition = readJson(`items/${item}.json`).model;
    if (effectiveTextures(definition.model, item).layer0 !== expected) {
        failures.add(`${item}: expected its original texture ${expected}`);
    }
}

for (const item of ['potion', 'potion_antidote']) {
    const definition = readJson(`items/${item}.json`).model;
    const textures = effectiveTextures(definition.model, item);
    if (textures.layer0 !== 'minecraft:item/potion_overlay' || textures.layer1 !== 'minecraft:item/potion' ||
        definition.tints?.[0]?.type !== 'minecraft:constant' || definition.tints[0].value !== 0x00ff00) {
        failures.add(`${item}: expected the original green liquid overlay under the vanilla bottle`);
    }
}

for (const wood of ['rowan', 'alder', 'hawthorn']) {
    const slab = wood === 'rowan' ? 'witchwoodslab' : `witchwoodslab_${wood}`;
    for (const block of [slab, `stairswood${wood}`, `${wood}_fence`, `${wood}_fence_gate`]) {
        const texture = `witchery:block/planks_${wood}`;
        modelReferences(readJson(`blockstates/${block}.json`), modelId => {
            const textures = Object.values(effectiveTextures(modelId, block));
            if (!textures.includes(texture) || textures.some(value => value !== texture)) {
                failures.add(`${block}: ${modelId} must use the ${wood} planks texture`);
            }
        });
    }
}

modelReferences(readJson('blockstates/alderwooddoor.json'), modelId => {
    const { bottom, top } = effectiveTextures(modelId, 'alderwooddoor');
    if (bottom !== 'witchery:block/door_alder_lower' || top !== 'witchery:block/door_alder_upper') {
        failures.add(`alderwooddoor: ${modelId} must use the alder door textures`);
    }
});

const hat = readJson('items/witchhat.json').model;
const hatDye = readJson('equipment/witchhat.json').layers.humanoid[0].dyeable;
if (hat.tints?.[0]?.type !== 'minecraft:dye' || hat.tints[0].default !== (0xff000000 | 2628115) ||
    hatDye?.color_when_undyed !== (hat.tints[0].default & 0xffffff)) {
    failures.add('witchhat: the item and the worn model must use the original default and dye color');
}

const mirror = readJson('items/mirrorwall.json').model;
const mirrorTextures = effectiveTextures(mirror.model, 'mirrorwall');
if (mirror.tints?.[0]?.type !== 'minecraft:constant' || mirror.tints[0].value !== 0xccddff ||
    mirrorTextures.end !== 'witchery:block/mirrorwall_still' || mirrorTextures.side !== 'witchery:block/mirrorwall_flow') {
    failures.add('mirrorwall: the item must use the original blue tint and opaque mirror animation');
}

const originalWheel = models.get('block/spinningwheel');
const splitWheel = ['spinningwheel_frame', 'spinningwheel_rotor', 'spinningwheel_spool']
    .flatMap(name => models.get(`block/${name}`).elements).map(element => JSON.stringify(element)).sort();
if (JSON.stringify(splitWheel) !== JSON.stringify(originalWheel.elements.map(element => JSON.stringify(element)).sort())) {
    failures.add('spinningwheel: the placed frame and moving parts must preserve the item model geometry');
}

const distilleryBottle = models.get('block/distillery_bottle');
if (distilleryBottle.textures.all !== 'witchery:block/distillery' || distilleryBottle.elements.length !== 3) {
    failures.add('distillery: the rack bottle must have its original body, neck and lid texture');
}

assert.equal(failures.size, 0, [...failures].sort().join('\n'));
console.log(`Witchery: checked ${models.size} models, ${expectedEggs.length} spawn eggs, and item, blockstate, equipment, fluid and client texture references`);
