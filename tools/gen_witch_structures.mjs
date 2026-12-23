import { writeStructureTemplate } from './structure_nbt.mjs';

// Layouts transcribed from 1.7.10 ComponentShack and ComponentCoven.
function template(name, size, build) {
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

    function fill(x0, y0, z0, x1, y1, z1, name, properties) {
        for (let x = x0; x <= x1; x++) {
            for (let y = y0; y <= y1; y++) {
                for (let z = z0; z <= z1; z++) place(x, y, z, name, properties);
            }
        }
    }

    build(place, fill);
    writeStructureTemplate(name, { DataVersion: 4903, size, palette, blocks: [...blocks.values()], entities: [] });
}

const stairs = facing => ({ facing, half: 'bottom', shape: 'straight', waterlogged: 'false' });
const pane = axis => ({
    north: String(axis === 'z'), south: String(axis === 'z'),
    east: String(axis === 'x'), west: String(axis === 'x'), waterlogged: 'false',
});
const door = half => ({ facing: 'south', half, hinge: 'left', open: 'false', powered: 'false' });

template('shack', [7, 10, 7], (place, fill) => {
    fill(0, 1, 0, 6, 9, 6, 'air');
    fill(0, 0, 1, 6, 1, 5, 'cobblestone');
    fill(0, 2, 1, 6, 3, 5, 'oak_planks');
    fill(1, 1, 2, 5, 3, 4, 'air');
    for (const x of [0, 6]) {
        for (const z of [1, 5]) fill(x, 1, z, x, 3, z, 'spruce_log', { axis: 'y' });
        fill(x, 4, 2, x, 4, 4, 'spruce_log', { axis: 'z' });
    }
    for (let x = 0; x < 7; x++) {
        for (let z = 0; z < 7; z++) {
            const y = [3, 4, 5, 5, 5, 4, 3][z];
            if (z === 3) place(x, y, z, 'spruce_planks');
            else place(x, y, z, 'spruce_stairs', stairs(z < 3 ? 'south' : 'north'));
        }
    }
    for (const [x, z] of [[2, 1], [2, 5], [4, 5], [0, 3], [6, 3]]) {
        place(x, 2, z, 'glass_pane', pane(x === 0 || x === 6 ? 'z' : 'x'));
    }
    place(4, 1, 1, 'oak_door', door('lower'));
    place(4, 2, 1, 'oak_door', door('upper'));
    place(1, 1, 4, 'birch_planks');
    place(1, 2, 4, 'torch');
    place(1, 1, 3, 'birch_stairs', stairs('west'));
    place(2, 1, 4, 'birch_stairs', stairs('north'));
    place(2, 1, 3, 'oak_fence', { east: 'false', west: 'false', north: 'false', south: 'false', waterlogged: 'false' });
    place(2, 2, 3, 'oak_pressure_plate', { powered: 'false' });
    place(1, 1, 2, 'chest', { facing: 'east', type: 'single', waterlogged: 'false' },
        { id: 'minecraft:chest', LootTable: 'witchery:chests/shack' });
});

template('coven', [11, 4, 11], (place, fill) => {
    for (const [x0, z0, x1, z1] of [[3, 0, 7, 10], [0, 3, 10, 7], [1, 1, 9, 9]]) {
        fill(x0, 0, z0, x1, 0, z1, 'grass_block', { snowy: 'false' });
        fill(x0, 1, z0, x1, 3, z1, 'air');
    }
    fill(4, 1, 4, 6, 1, 6, 'chiseled_stone_bricks');
    place(5, 1, 5, 'water', { level: '0' });
    place(5, 0, 5, 'dispenser', { facing: 'east', triggered: 'false' },
        { id: 'minecraft:dispenser', LootTable: 'minecraft:chests/abandoned_mineshaft' });
    for (const i of [4, 6]) place(i, 0, i, 'spawner', undefined, {
        id: 'minecraft:mob_spawner', SpawnData: { entity: { id: 'minecraft:witch' } },
    });

    const diagonals = [[1, 2], [2, 1], [8, 1], [9, 2], [9, 8], [8, 9], [2, 9], [1, 8]];
    const cardinals = [[4, 0], [6, 0], [10, 4], [10, 6], [6, 10], [4, 10], [0, 4], [0, 6]];
    for (const [x, z] of diagonals) {
        place(x, 1, z, 'cobblestone');
        place(x, 2, z, 'cracked_stone_bricks');
        place(x, 3, z, 'cobblestone');
    }
    for (const [x, z] of cardinals) {
        place(x, 1, z, 'cobblestone');
        place(x, 2, z, 'cobblestone');
        place(x, 3, z, 'cracked_stone_bricks');
    }
    for (const [x, z] of [[3, 1], [5, 0], [7, 1], [9, 3], [10, 5], [9, 7],
                            [7, 9], [5, 10], [3, 9], [1, 7], [0, 5], [1, 3]]) {
        place(x, 3, z, 'cracked_stone_bricks');
    }
    place(3, 1, 0, 'cobweb');
    place(10, 2, 7, 'cobweb');
    place(0, 3, 7, 'cobweb');
});
