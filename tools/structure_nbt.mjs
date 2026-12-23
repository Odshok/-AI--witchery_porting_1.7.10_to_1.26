import { mkdirSync, writeFileSync } from 'node:fs';
import { gzipSync } from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { dirname } from 'node:path';

// The templates use byte, int, double, string, list and compound NBT tags.
function int(value, bytes = 4) {
    const buffer = Buffer.alloc(bytes);
    if (bytes === 2) buffer.writeUInt16BE(value);
    else buffer.writeInt32BE(value);
    return buffer;
}
function string(value) {
    const bytes = Buffer.from(value, 'utf8');
    return Buffer.concat([int(bytes.length, 2), bytes]);
}
function type(value) {
    if (typeof value === 'boolean') return 1;
    if (typeof value === 'number') return Number.isInteger(value) ? 3 : 6;
    if (typeof value === 'string') return 8;
    if (Array.isArray(value)) return 9;
    return 10;
}
function payload(value, tag = type(value)) {
    switch (tag) {
        case 1: return Buffer.from([Number(value)]);
        case 3: return int(value);
        case 6: {
            const buffer = Buffer.alloc(8);
            buffer.writeDoubleBE(value);
            return buffer;
        }
        case 8: return string(value);
        case 9: {
            const elementTag = value.length ? (value.some(child => type(child) === 6) ? 6 : type(value[0])) : 0;
            return Buffer.concat([Buffer.from([elementTag]), int(value.length),
                ...value.map(child => payload(child, elementTag))]);
        }
        case 10: return Buffer.concat([
            ...Object.entries(value).flatMap(([key, child]) => [Buffer.from([type(child)]), string(key), payload(child)]),
            Buffer.from([0]),
        ]);
    }
}

export function writeStructureTemplate(name, template) {
    const data = Buffer.concat([Buffer.from([10, 0, 0]), payload(template)]);
    const out = fileURLToPath(new URL('../witchery-neoforge-26.2/src/main/resources/data/witchery/structure/' + name + '.nbt', import.meta.url));
    mkdirSync(dirname(out), { recursive: true });
    writeFileSync(out, gzipSync(data));
    console.log('Wrote ' + template.blocks.length + ' local blocks to ' + out);
}
