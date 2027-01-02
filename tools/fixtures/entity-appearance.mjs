import { pathToFileURL } from 'node:url';

// For an isolated dev world, run "node tools/fixtures/entity-appearance.mjs setup".
// Execute the printed commands in order, waiting for the chunks after forceload add.
// The ghosts and familiars modes accept a player name and print the camera command.
export const bounds = '608 638 633 670';
export const views = {
    ghosts: '616 222 653.5 180 18',
    familiars: '616 222 672.5 180 18',
};

const examples = [
    ['spectre', 610, 645, 'Obscured:1b'],
    ['spectre', 612, 645, 'Obscured:0b'],
    ['banshee', 614, 645, ''],
    ['poltergeist', 616, 645, ''],
    ['spirit', 618, 645, 'FeatherColor:16728128', 221],
    ['spirit', 620, 645, 'FeatherColor:43775', 221],
    ['minecraft:husk', 622, 645, 'CustomName:{text:"Opaque"},CustomNameVisible:1b'],
    ['familiar', 610, 664, 'ItemToFind:-1'],
    ['familiar', 612, 664, 'ItemToFind:0'],
    ['minecraft:pig', 614, 664, ''],
    ['owl', 616, 664, 'FeatherColor:0'],
    ['owl', 618, 664, 'FeatherColor:10,equipment:{mainhand:{id:"minecraft:gold_ingot",count:1}}'],
    ['toad', 620, 664, 'SkinColor:14'],
    ['toad', 622, 664, 'SkinColor:11,Age:-24000'],
];

export function backdrop(light) {
    const color = light ? 'white_concrete' : 'black_concrete';
    return [643, 662].map(z => `fill 608 220 ${z} 623 225 ${z} minecraft:${color}`);
}

export function placeEntities(reverse = false) {
    const ordered = reverse ? examples.toReversed() : examples;
    return ordered.map(([type, x, z, fields, y = 220]) => {
        const id = type.includes(':') ? type : `witchery:${type}`;
        const tags = 'Tags:["witchery_appearance_fixture"],NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Silent:1b';
        return `summon ${id} ${x} ${y} ${z} {${tags}${fields ? ',' + fields : ''}}`;
    });
}

function clearSceneEntities(tag, disposalPosition) {
    const entities = `@e[tag=${tag}]`;
    return [
        // Some mobs cap damage per hit. Lower their health before using the kill command.
        `tp ${entities} ${disposalPosition}`,
        `execute as ${entities} run data merge entity @s {Health:1.0f}`,
        `kill ${entities}`,
    ];
}

export const clearEntities = clearSceneEntities('witchery_appearance_fixture', '608 205 642');

export function setup(reverse = false) {
    return [
        'fill 608 219 642 623 219 666 minecraft:smooth_stone',
        ...backdrop(false),
        ...placeEntities(reverse),
    ];
}

export const cleanup = [...clearEntities, 'fill 608 219 642 623 225 666 minecraft:air'];

export const bossBounds = '608 680 639 711';
export const bossView = '618.5 222.5 700.5 180 10';
const bossTag = 'witchery_glint_bosses';

export function setupBossScene() {
    const fixtures = [
        ['hornedhuntsman', 611, ''],
        ['goblingulg', 615, ''],
        ['goblinmog', 618, ',equipment:{mainhand:{id:"minecraft:bow",count:1}}'],
        ['goblin', 621, ''],
        ['death', 624, ''],
    ];
    const tags = `Tags:["${bossTag}"],NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Silent:1b`;
    const items = ['huntsmanspear', 'mysticbranch', 'canesword'];
    const itemsOnGround = items.map((item, index) => {
        const enchantment = item === 'canesword' ? ',components:{"minecraft:enchantments":{"minecraft:unbreaking":1}}' : '';
        return `summon minecraft:item ${616 + index * 2} 220.25 693 {Tags:["witchery_glint_items"],NoGravity:1b,PickupDelay:32767,Age:-32768,Item:{id:"witchery:${item}",count:1${enchantment}}}`;
    });
    return [
        'fill 608 219 685 627 219 701 minecraft:smooth_stone',
        'fill 608 220 686 627 226 686 minecraft:gray_concrete',
        ...fixtures.map(([id, x, equipment]) => `summon witchery:${id} ${x} 220 688 {${tags}${equipment}}`),
        ...itemsOnGround,
    ];
}

export const bossScreen = (closed) => `fill 608 220 691 627 226 691 minecraft:${closed ? 'stone' : 'air'}`;
export const bossCleanup = [
    ...clearSceneEntities(bossTag, '608 205 685'),
    'kill @e[tag=witchery_glint_items]',
    'fill 608 219 685 627 226 701 minecraft:air',
];

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
    const [mode, player = '@s'] = process.argv.slice(2);
    const commands = {
        setup: [`forceload add ${bounds}`, 'time set noon', ...setup()],
        dark: backdrop(false),
        light: backdrop(true),
        reverse: [...clearEntities, ...placeEntities(true)],
        cleanup: [...cleanup, `forceload remove ${bounds}`],
        ghosts: [`tp ${player} ${views.ghosts}`],
        familiars: [`tp ${player} ${views.familiars}`],
        bosses: [`tp ${player} ${bossView}`],
        'boss-setup': [`forceload add ${bossBounds}`, 'time set noon', 'weather clear 100000', ...setupBossScene()],
        'boss-wall': [bossScreen(true)],
        'boss-unwall': [bossScreen(false)],
        'boss-cleanup': [...bossCleanup, `forceload remove ${bossBounds}`],
    };
    if (Object.hasOwn(commands, mode)) {
        console.log(commands[mode].join('\n'));
    } else {
        console.error('Choose setup, dark, light, reverse, cleanup, ghosts, familiars, bosses, boss-setup, boss-wall, boss-unwall or boss-cleanup.');
        process.exitCode = 1;
    }
}
