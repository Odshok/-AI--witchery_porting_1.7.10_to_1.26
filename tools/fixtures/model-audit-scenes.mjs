import {pathToFileURL} from 'node:url';

// Commands for an isolated test world. Keep the fixture chunks loaded before staging a view.
export const worldBounds = '640 720 687 767';
export const worldMarker = '656 218 747';
export const camera = '665.5 242 758.5 180 53';
export const fluids = ['brew', 'disease', 'hollowtears', 'spiritflowing'];

export function liquidStage(high) {
    const commands = [];
    for (const [row, fluid] of fluids.entries()) {
        for (let column = 0; column < 8; column++) {
            const level = column + (high ? 8 : 0);
            commands.push(`setblock ${658 + column * 2} 220 ${735 + row * 3} witchery:${fluid}[level=${level}] strict`);
        }
    }
    commands.push(`setblock ${worldMarker} minecraft:${high ? 'gold_block' : 'iron_block'}`);
    return commands;
}

export const floor = [
    'fill 655 219 732 675 219 747 minecraft:smooth_stone',
    'weather clear 100000',
    'time set noon',
    'tick freeze',
];

export const clouds = [
    'fill 655 220 732 675 220 747 minecraft:air',
    'tp ModelAudit 665.5 229 750.5 180 38',
    'fill 660 220 737 662 221 739 witchery:brewgas{Items:"minecraft:sugar",Color:14237799,Duration:120,Expansion:0} strict',
    'fill 669 220 737 671 220 741 witchery:brewliquid{Items:"minecraft:sugar",Color:3372015,Duration:120,Expansion:0} strict',
    'tick unfreeze',
    `setblock ${worldMarker} minecraft:emerald_block`,
];

export const cleanup = [
    'fill 655 219 732 675 221 747 minecraft:air',
    `setblock ${worldMarker} minecraft:air`,
    'tick unfreeze',
    `forceload remove ${worldBounds}`,
];

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
    const stages = {
        load: [`forceload add ${worldBounds}`],
        floor: ['gamemode spectator ModelAudit', `tp ModelAudit ${camera}`, ...floor],
        low: liquidStage(false),
        high: liquidStage(true),
        clouds,
        cleanup,
    };
    const commands = stages[process.argv[2]];
    if (commands) console.log(commands.join('\n'));
    else {
        console.error(`Choose one of ${Object.keys(stages).join(', ')}`);
        process.exitCode = 1;
    }
}
