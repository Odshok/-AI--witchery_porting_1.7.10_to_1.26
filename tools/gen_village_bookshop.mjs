import { writeStructureTemplate } from './structure_nbt.mjs';

// ComponentVillageBookShop, with the road joining the original front steps.
const palette = [];
const indices = new Map();
const blocks = new Map();
function place(x, y, z, name, properties, nbt) {
    const state = { Name: 'minecraft:' + name, ...(properties ? { Properties: properties } : {}) };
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
const stair = facing => ({ facing, half: 'bottom', shape: 'straight', waterlogged: 'false' });
fill(1, 0, 1, 8, 0, 6, 'cobblestone');
fill(2, 0, 2, 7, 0, 5, 'oak_planks');
fill(1, 1, 0, 8, 7, 6, 'air');
fill(1, 1, 3, 8, 5, 6, 'cobblestone');
fill(1, 6, 4, 8, 6, 5, 'cobblestone');
fill(1, 4, 1, 8, 4, 2, 'cobblestone');
fill(2, 1, 4, 7, 4, 5, 'air');
fill(2, 1, 3, 7, 3, 3, 'oak_planks');
fill(3, 2, 3, 6, 3, 3, 'air');
place(6, 1, 3, 'air');
for (const x of [3, 6]) place(x, 4, 4, 'wall_torch', { facing: 'south' });
for (const x of [1, 8]) {
    fill(x, 2, 4, x, 4, 5, 'oak_planks');
    fill(x, 1, 1, x, 3, 1, 'oak_fence');
}
fill(2, 2, 6, 7, 4, 6, 'oak_planks');
for (let x = 3; x <= 6; x++) place(x, 0, 0, 'cobblestone_stairs', stair('south'));
for (let x = 1; x <= 8; x++) for (let y = 5; y <= 7; y++) {
    place(x, y, y - 3, 'oak_stairs', stair('south'));
    place(x, y, 12 - y, 'oak_stairs', stair('north'));
}
place(2, 1, 4, 'chest', { facing: 'east', type: 'single', waterlogged: 'false' }, { id: 'minecraft:chest', LootTable: 'witchery:chests/bookshop' });
place(4, 0, 0, 'jigsaw', { orientation: 'north_up' }, {
    id: 'minecraft:jigsaw', name: 'minecraft:building_entrance', target: 'minecraft:building_entrance', pool: 'minecraft:empty', joint: 'aligned',
    final_state: 'minecraft:cobblestone_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]',
});
// Frames are populated from the configured book pool as each chunk is placed.
writeStructureTemplate('village/bookshop', { DataVersion: 4903, size: [10, 8, 9], palette, blocks: [...blocks.values()], entities: [] });
