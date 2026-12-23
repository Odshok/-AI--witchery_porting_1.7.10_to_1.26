import { writeStructureTemplate } from './structure_nbt.mjs';

// ComponentVillageApothecary: 9×9×6 body, with the original porch and two roof eaves.
// Local Z=1 is the front wall; the entrance jigsaw and sign use Z=0.
const palette = [];
const indices = new Map();
const blocks = new Map();
function place(x, y, z, name, properties, nbt) {
    const state = { Name: name.includes(':') ? name : 'minecraft:' + name, ...(properties ? { Properties: properties } : {}) };
    const key = JSON.stringify(state);
    if (!indices.has(key)) {
        indices.set(key, palette.length);
        palette.push(state);
    }
    const pos = [x, y, z];
    blocks.set(pos.join(','), { pos, state: indices.get(key), ...(nbt ? { nbt } : {}) });
}
function fill(x0, y0, z0, x1, y1, z1, name) {
    for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) place(x, y, z, name);
}
const stair = (facing, half = 'bottom') => ({ facing, half, shape: 'straight', waterlogged: 'false' });
const pane = axis => ({ north: String(axis === 'z'), south: String(axis === 'z'), east: String(axis === 'x'), west: String(axis === 'x'), waterlogged: 'false' });
fill(0, 0, 1, 8, 8, 6, 'air');
fill(0, 0, 1, 8, 0, 6, 'cobblestone');
fill(0, 5, 1, 8, 5, 6, 'cobblestone');
fill(0, 6, 2, 8, 6, 5, 'cobblestone');
fill(0, 7, 3, 8, 7, 4, 'cobblestone');
for (let k = -1; k <= 2; k++) for (let x = 0; x <= 8; x++) {
    place(x, 6 + k, 1 + k, 'oak_stairs', stair('south'));
    place(x, 6 + k, 6 - k, 'oak_stairs', stair('north'));
}
for (let y = 1; y <= 4; y++) {
    const wall = y === 1 ? 'cobblestone' : 'oak_planks';
    for (const x of [0, 8]) fill(x, y, 1, x, y, 6, wall);
    for (const z of [1, 6]) fill(1, y, z, 7, y, z, wall);
    for (const x of [0, 8]) for (const z of [1, 6]) place(x, y, z, 'cobblestone');
}
for (const x of [4, 5, 6]) for (const y of [2, 3]) place(x, y, 1, 'glass_pane', pane('x'));
for (const x of [0, 8]) for (const y of [2, 3]) for (const z of [3, 4]) place(x, y, z, 'glass_pane', pane('z'));
for (const x of [2, 3, 5, 6]) for (const y of [2, 3]) place(x, y, 6, 'glass_pane', pane('x'));
for (const z of [2, 5]) fill(1, 4, z, 7, 4, z, 'oak_planks');
place(7, 1, 2, 'water_cauldron', { level: '3' });
place(5, 1, 4, 'birch_stairs', stair('north', 'top'));
place(5, 1, 2, 'birch_stairs', stair('south', 'top'));
place(5, 1, 3, 'birch_slab', { type: 'top', waterlogged: 'false' });
place(5, 2, 4, 'torch');
place(5, 2, 2, 'potted_cactus');
place(7, 0, 2, 'chest', { facing: 'west', type: 'single', waterlogged: 'false' }, { id: 'minecraft:chest', LootTable: 'witchery:chests/apothecary' });
// A distinct modern job site for the original apothecary profession.
place(6, 1, 5, 'witchery:distilleryidle', { facing: 'north', lit: 'false' });
for (const [y, half] of [[1, 'lower'], [2, 'upper']]) place(1, y, 1, 'oak_door', { facing: 'south', half, hinge: 'left', open: 'false', powered: 'false' });
place(1, 3, 0, 'oak_wall_sign', { facing: 'north', waterlogged: 'false' }, { id: 'minecraft:sign', front_text: {
    messages: [{text: ''}, {translate: 'witchery.structure.apothecary.name'}, {text: ''}, {text: ''}], color: 'black', has_glowing_text: false,
}});
place(1, 0, 0, 'jigsaw', { orientation: 'north_up' }, {
    id: 'minecraft:jigsaw', name: 'minecraft:building_entrance', target: 'minecraft:building_entrance', pool: 'minecraft:empty', joint: 'aligned',
    final_state: 'minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]',
});
// A single XP point locks this generated resident's profession until it claims its nearby job site.
const entities = [{ pos: [2.5, 1, 3.5], blockPos: [2, 1, 3], nbt: { id: 'minecraft:villager', PersistenceRequired: true,
    VillagerData: { type: 'minecraft:plains', profession: 'witchery:apothecary', level: 1 }, Xp: 1 } }];
writeStructureTemplate('village/apothecary', { DataVersion: 4903, size: [9, 9, 8], palette, blocks: [...blocks.values()], entities });
