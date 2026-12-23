import { readFileSync } from 'node:fs';
import { writeStructureTemplate } from './structure_nbt.mjs';

// ComponentGoblinHut saves columns in X/Z order, with Y varying fastest.
const source = readFileSync(new URL('../refs/auram-witchery-1.20.1/old-1.7.10/com/emoniph/witchery/worldgen/ComponentGoblinHut.java', import.meta.url), 'utf8');
const entries = [...source.matchAll(/nbtBlock\.func_74778_a\("n", "minecraft:([^"\n]+)"\);\s*(?:nbtBlock\.func_74768_a\("m", (\d+)\);\s*)?nbtList\.func_74742_a\(nbtBlock\);/g)];
const size = ['xMax', 'yMax', 'zMax'].map(axis => Number(source.match(new RegExp(`nbtSchematic\\.func_74768_a\\("${axis}", (\\d+)\\)`))[1]));
if (size.join(',') !== '7,6,7' || entries.length !== 294) throw new Error('Unexpected goblin hut schematic');

const wood = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak'];
const stairsFacing = ['east', 'west', 'south', 'north'];
const doorMeta = entries.map(([, name, data], index) => name === 'wooden_door' ? [index, Number(data ?? 0)] : null).filter(Boolean);
if (doorMeta.length !== 2 || doorMeta[1][0] !== doorMeta[0][0] + 1 || !(doorMeta[1][1] & 8)) throw new Error('Unexpected door');
const [lower, upper] = doorMeta.map(([, data]) => data);
function state(name, meta) {
    let properties;
    if (name.endsWith('_stairs')) {
        properties = { facing: stairsFacing[meta & 3], half: meta & 4 ? 'top' : 'bottom', shape: 'straight', waterlogged: 'false' };
    } else if (name === 'wooden_slab') {
        name = wood[meta & 7] + '_slab';
        properties = { type: meta & 8 ? 'top' : 'bottom', waterlogged: 'false' };
    } else if (name === 'stone_slab' && (meta & 7) === 3) {
        name = 'cobblestone_slab';
        properties = { type: meta & 8 ? 'top' : 'bottom', waterlogged: 'false' };
    } else if (name === 'wooden_door') {
        name = 'oak_door';
        properties = { facing: ['east', 'south', 'west', 'north'][lower & 3], half: meta & 8 ? 'upper' : 'lower',
            hinge: upper & 1 ? 'right' : 'left', open: String(!!(lower & 4)), powered: String(!!(upper & 2)) };
    } else if (name === 'planks') {
        name = wood[meta] + '_planks';
    } else if (name === 'log') {
        name = wood[meta & 3] + '_log';
        properties = { axis: ['y', 'x', 'z'][meta >> 2] };
    } else if (name === 'fence' && meta === 0) {
        name = 'oak_fence';
        properties = { north: 'false', south: 'false', east: 'false', west: 'false', waterlogged: 'false' };
    } else if (name !== 'air' && !(name === 'cauldron' && meta === 0) && !(name === 'torch' && meta === 5)) {
        throw new Error(`Unmapped legacy block ${name}:${meta}`);
    }
    return { Name: 'minecraft:' + name, ...(properties ? { Properties: properties } : {}) };
}
const palette = [];
const indices = new Map();
const blocks = entries.map(([, name, data], index) => {
    const block = state(name, Number(data ?? 0));
    const key = JSON.stringify(block);
    if (!indices.has(key)) {
        indices.set(key, palette.length);
        palette.push(block);
    }
    return { pos: [Math.floor(index / 42), index % 6, Math.floor(index / 6) % 7], state: indices.get(key) };
});
writeStructureTemplate('goblin_hut', { DataVersion: 4903, size, palette, blocks, entities: [] });
