import { writeStructureTemplate } from './structure_nbt.mjs';

// ComponentVillageWitchHut has a 4×6×5 body and a separate entrance stair at Z=-1.
// Shift the body by one block to include that stair as the road-facing jigsaw.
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
fill(0, 0, 1, 3, 5, 5, 'air');
fill(0, 0, 1, 3, 0, 5, 'cobblestone');
for (let y = 1; y <= 3; y++) {
    fill(0, y, 2, 0, y, 4, 'oak_planks');
    fill(3, y, 2, 3, y, 4, 'oak_planks');
    fill(0, y, 1, 3, y, 1, 'birch_planks');
    fill(0, y, 5, 3, y, 5, 'birch_planks');
    fill(1, y, 1, 2, y, 1, 'oak_planks');
    fill(1, y, 5, 2, y, 5, 'oak_planks');
}
for (const x of [0, 3]) for (const z of [1, 5]) place(x, 3, z, 'spruce_planks');
for (const x of [0, 3]) fill(x, 4, 2, x, 4, 4, 'spruce_planks');
for (const z of [1, 5]) fill(1, 4, z, 2, 4, z, 'spruce_planks');
fill(1, 5, 2, 2, 5, 4, 'spruce_planks');
const pane = { north: 'true', south: 'true', east: 'false', west: 'false', waterlogged: 'false' };
place(0, 2, 3, 'glass_pane', pane);
place(3, 2, 3, 'glass_pane', pane);
place(1, 1, 4, 'water_cauldron', { level: '3' });
place(2, 1, 4, 'witchery:witchlog', { axis: 'y', wood_type: 'rowan' });
place(2, 2, 4, 'potted_spruce_sapling');
for (const [y, half] of [[1, 'lower'], [2, 'upper']]) {
    place(1, y, 1, 'oak_door', { facing: 'south', half, hinge: 'left', open: 'false', powered: 'false' });
}
place(1, 0, 0, 'jigsaw', { orientation: 'north_up' }, {
    id: 'minecraft:jigsaw', name: 'minecraft:building_entrance', target: 'minecraft:building_entrance',
    pool: 'minecraft:empty', joint: 'aligned',
    final_state: 'minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]',
});
// Like a vanilla structure entity, the resident is created only in the chunk of its blockPos.
const entities = [{ pos: [1.5, 1, 3.5], blockPos: [1, 1, 3], nbt: { id: 'witchery:covenwitch', PersistenceRequired: true } }];
writeStructureTemplate('village/witch_hut', { DataVersion: 4903, size: [4, 6, 6], palette, blocks: [...blocks.values()], entities });
