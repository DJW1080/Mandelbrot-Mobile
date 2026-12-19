// Encode the generated scanlines without requiring any third-party libraries.
const zlib = require('node:zlib');
const data = require('node:fs').readFileSync(0);
const start = data.indexOf(10) + 1;
const [width, height] = data.toString('ascii', 0, start - 1).split(' ').map(Number);
function u32(value) {
    const buf = Buffer.alloc(4);
    buf.writeUInt32BE(value >>> 0);
    return buf;
}
function chunk(type, bytes) {
    const block = Buffer.concat([Buffer.from(type), bytes]);
    let crc = -1;
    for (const b of block) {
        crc ^= b;
        for (let i = 0; i < 8; ++i) crc = (crc >>> 1) ^ ((crc & 1) * 0xedb88320);
    }
    process.stdout.write(Buffer.concat([u32(bytes.length), block, u32(~crc)]));
}
process.stdout.write(Buffer.from('89504e470d0a1a0a', 'hex'));
chunk('IHDR', Buffer.concat([u32(width), u32(height), Buffer.from([8, 2, 0, 0, 0])]));
const stride = 3 * width;
const rows = Buffer.alloc((stride + 1) * height);
for (let y = 0; y < height; y++) {
    const offset = (1 + stride) * y;
    rows[offset] = 1;
    for (let x = 0; x < stride; ++x) {
        const i = start + y * stride + x;
        rows[offset + 1 + x] = data[i] - (x < 3 ? 0 : data[i - 3]);
    }
}
chunk('IDAT', zlib.deflateSync(rows, { level: 9 }));
chunk('IEND', Buffer.alloc(0));
