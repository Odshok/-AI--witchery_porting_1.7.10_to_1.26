import { writeStructureTemplate } from './structure_nbt.mjs';

// Minecraft 26.2 structure template. Local coordinates match ComponentWickerMan (1.7.10).
const size = [6, 8, 5];
const palette = [
    { Name: 'minecraft:air' },
    { Name: 'minecraft:grass_block', Properties: { snowy: 'false' } },
    { Name: 'minecraft:poppy' },
    { Name: 'minecraft:hay_block', Properties: { axis: 'x' } },
    { Name: 'minecraft:hay_block', Properties: { axis: 'y' } },
    { Name: 'minecraft:hay_block', Properties: { axis: 'z' } },
    { Name: 'minecraft:spawner' },
];
const [air, grass, poppy, hayX, hayY, hayZ, spawner] = palette.map((_, index) => index);
const blocks = new Map();

function put(x, y, z, state, nbt) {
    const pos = [x, y, z];
    blocks.set(pos.join(','), { pos, state, ...(nbt ? { nbt } : {}) });
}

for (let x = 0; x < size[0]; x++) {
    for (let z = 0; z < size[2]; z++) {
        if ((x >= 1 && x <= 4) || z === 2) {
            put(x, 0, z, grass);
            for (let y = 1; y < size[1]; y++) put(x, y, z, air);
        }
    }
}
for (const [x, z] of [[1, 0], [4, 0], [0, 2], [5, 2], [4, 4], [1, 4]]) {
    put(x, 1, z, poppy);
}
for (const [y, row] of [
    [1, [air, hayX, hayX, air]],
    [2, [air, hayX, hayX, air]],
    [3, [hayZ, hayX, hayX, hayZ]],
    [4, [hayX, hayY, hayY, hayX]],
    [5, [hayY, hayY, hayY, hayY]],
    [6, [air, hayZ, hayZ, air]],
    [7, [air, hayZ, hayZ, air]],
]) {
    row.forEach((state, index) => put(index + 1, y, 2, state));
}
put(2, 0, 2, spawner, { id: 'minecraft:mob_spawner', SpawnData: { entity: { id: 'minecraft:zombie' } } });

writeStructureTemplate('wicker_man', { DataVersion: 4903, size, palette, blocks: [...blocks.values()], entities: [] });
