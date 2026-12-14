/**
 * Kịch bản kiểm thử WebSocket Relay PvP 1v1 (/ws/pvp).
 * Lưu ý: Script này KHÔNG tự khởi động server — giả định server đang chạy sẵn tại http://localhost:3000.
 *
 * Chạy thử:
 *   cd server && node test_pvp_ws.js
 */

const WebSocket = require('ws');
const { performance } = require('perf_hooks');

const WS_BASE = process.env.PVP_WS_URL || 'ws://localhost:3000/ws/pvp';
const ROOM_ID = `test_room_${Date.now()}_${Math.floor(Math.random() * 100000)}`;

const STATE_COUNT = 50;
const STATE_INTERVAL_MS = 20;
const FRAME_COUNT = 100;
const FRAME_SIZE_BYTES = 12 * 1024; // 12 KB
const FRAME_INTERVAL_MS = 100;      // 10 FPS

function sleep(ms) {
    return new Promise((resolve) => setTimeout(resolve, ms));
}

/** Tính trung bình, p95 và giá trị lớn nhất của mảng độ trễ (ms). */
function calcStats(values) {
    if (!values.length) {
        return { avg: Infinity, p95: Infinity, max: Infinity };
    }
    const sorted = [...values].sort((a, b) => a - b);
    const sum = sorted.reduce((acc, v) => acc + v, 0);
    const avg = sum / sorted.length;
    const p95Idx = Math.min(sorted.length - 1, Math.floor(sorted.length * 0.95));
    const p95 = sorted[p95Idx];
    const max = sorted[sorted.length - 1];
    return { avg, p95, max };
}

/** Mở một kết nối WebSocket tới phòng PvP và chờ sự kiện open. */
function connectClient(roomId, deviceId, username) {
    const url = `${WS_BASE}?roomId=${encodeURIComponent(roomId)}&deviceId=${encodeURIComponent(deviceId)}&username=${encodeURIComponent(username)}`;
    return new Promise((resolve, reject) => {
        const ws = new WebSocket(url);
        const timer = setTimeout(() => {
            try { ws.terminate(); } catch (_) {}
            reject(new Error(`Hết thời gian kết nối cho ${username} (${url})`));
        }, 5000);

        ws.once('open', () => {
            clearTimeout(timer);
            resolve(ws);
        });
        ws.once('error', (err) => {
            clearTimeout(timer);
            reject(err);
        });
    });
}

async function run() {
    console.log(`=== KIỂM THỬ PVP WEBSOCKET RELAY ===`);
    console.log(`Server: ${WS_BASE} | Phòng: ${ROOM_ID}\n`);

    const clientA = await connectClient(ROOM_ID, 'dev_test_A', 'PlayerA');
    const clientB = await connectClient(ROOM_ID, 'dev_test_B', 'PlayerB');

    // Bộ thu dữ liệu trên phía B và A
    const receivedStateSeqs = [];
    const stateLatenciesMs = [];
    const frameLatenciesMs = [];
    let receivedFrames = 0;
    let peerLeftReceived = false;

    let resolveAllStates = null;
    let resolvePeerLeft = null;
    let resolvePong = null;
    let expectedPingTs = null;
    let measuredRttMs = -1;

    clientB.on('message', (data, isBinary) => {
        if (isBinary) {
            receivedFrames += 1;
            const buf = Buffer.isBuffer(data) ? data : Buffer.from(data);
            if (buf.length >= 8) {
                const sentTs = buf.readDoubleBE(0);
                const latency = Math.max(0, performance.now() - sentTs);
                frameLatenciesMs.push(latency);
            }
            return;
        }

        const text = typeof data === 'string' ? data : data.toString('utf8');
        let msg = null;
        try {
            msg = JSON.parse(text);
        } catch (_) {
            return;
        }

        if (msg.t === 'state') {
            receivedStateSeqs.push(msg.seq);
            if (typeof msg.ts === 'number') {
                stateLatenciesMs.push(Math.max(0, performance.now() - msg.ts));
            }
            if (receivedStateSeqs.length >= STATE_COUNT && resolveAllStates) {
                resolveAllStates();
                resolveAllStates = null;
            }
        } else if (msg.t === 'peer_left') {
            peerLeftReceived = true;
            if (resolvePeerLeft) {
                resolvePeerLeft();
                resolvePeerLeft = null;
            }
        }
    });

    clientA.on('message', (data, isBinary) => {
        if (isBinary) return;
        const text = typeof data === 'string' ? data : data.toString('utf8');
        let msg = null;
        try {
            msg = JSON.parse(text);
        } catch (_) {
            return;
        }
        if (msg.t === 'pong' && msg.ts === expectedPingTs) {
            measuredRttMs = Math.max(0, performance.now() - msg.ts);
            if (resolvePong) {
                resolvePong(measuredRttMs);
                resolvePong = null;
            }
        }
    });

    // -------------------------------------------------------------------------
    // BƯỚC 1: A gửi 50 gói tin state cách nhau 20 ms -> B đo độ trễ và thứ tự
    // -------------------------------------------------------------------------
    console.log(`[1/5] A gửi ${STATE_COUNT} gói state cách nhau ${STATE_INTERVAL_MS} ms...`);
    const waitStatesPromise = new Promise((resolve) => {
        resolveAllStates = resolve;
    });

    for (let seq = 1; seq <= STATE_COUNT; seq++) {
        const payload = JSON.stringify({
            t: 'state',
            reps: seq,
            score: seq * 100,
            angle: 90 + (seq % 70),
            hint: 'Tư thế tốt',
            seq,
            ts: performance.now()
        });
        clientA.send(payload);
        if (seq < STATE_COUNT) {
            await sleep(STATE_INTERVAL_MS);
        }
    }

    await Promise.race([waitStatesPromise, sleep(1500)]);

    let statesInOrder = receivedStateSeqs.length === STATE_COUNT;
    if (statesInOrder) {
        for (let i = 0; i < STATE_COUNT; i++) {
            if (receivedStateSeqs[i] !== i + 1) {
                statesInOrder = false;
                break;
            }
        }
    }
    const stateStats = calcStats(stateLatenciesMs);
    console.log(
        `      Nhận: ${receivedStateSeqs.length}/${STATE_COUNT} | Đúng thứ tự: ${statesInOrder} | ` +
        `Độ trễ avg=${stateStats.avg.toFixed(2)} ms, p95=${stateStats.p95.toFixed(2)} ms, max=${stateStats.max.toFixed(2)} ms`
    );

    // -------------------------------------------------------------------------
    // BƯỚC 2: A gửi 100 khung hình nhị phân 12 KB ở tốc độ 10 FPS -> B đếm & đo trễ
    // -------------------------------------------------------------------------
    console.log(`[2/5] A gửi ${FRAME_COUNT} khung hình nhị phân (${FRAME_SIZE_BYTES / 1024} KB) ở 10 FPS...`);
    const frameBuf = Buffer.alloc(FRAME_SIZE_BYTES, 0xab);
    for (let i = 0; i < FRAME_COUNT; i++) {
        frameBuf.writeDoubleBE(performance.now(), 0);
        clientA.send(frameBuf, { binary: true });
        if (i < FRAME_COUNT - 1) {
            await sleep(FRAME_INTERVAL_MS);
        }
    }
    // Chờ các khung cuối trên đường truyền đến hết phía B
    await sleep(400);

    const framePct = (receivedFrames / FRAME_COUNT) * 100;
    const frameStats = calcStats(frameLatenciesMs);
    console.log(
        `      Nhận: ${receivedFrames}/${FRAME_COUNT} (${framePct.toFixed(1)}%) | ` +
        `Độ trễ avg=${frameStats.avg.toFixed(2)} ms, p95=${frameStats.p95.toFixed(2)} ms, max=${frameStats.max.toFixed(2)} ms`
    );

    // -------------------------------------------------------------------------
    // BƯỚC 3: A gửi ping và chờ pong từ server để đo RTT
    // -------------------------------------------------------------------------
    console.log(`[3/5] A gửi ping đo RTT tới server...`);
    const waitPongPromise = new Promise((resolve) => {
        resolvePong = resolve;
    });
    expectedPingTs = performance.now();
    clientA.send(JSON.stringify({ t: 'ping', ts: expectedPingTs }));
    await Promise.race([waitPongPromise, sleep(2000)]);
    const pongOk = measuredRttMs >= 0;
    console.log(`      Pong nhận được: ${pongOk} | RTT=${pongOk ? measuredRttMs.toFixed(2) + ' ms' : 'N/A'}`);

    // -------------------------------------------------------------------------
    // BƯỚC 4: Client thứ 3 (C) vào cùng phòng phải bị từ chối với mã đóng 4001
    // -------------------------------------------------------------------------
    console.log(`[4/5] Kiểm tra client thứ 3 vào cùng phòng phải bị từ chối (mã 4001)...`);
    const thirdCloseCode = await new Promise((resolve) => {
        const urlC = `${WS_BASE}?roomId=${encodeURIComponent(ROOM_ID)}&deviceId=dev_test_C&username=PlayerC`;
        const clientC = new WebSocket(urlC);
        const timer = setTimeout(() => {
            try { clientC.terminate(); } catch (_) {}
            resolve(-1);
        }, 3000);

        clientC.once('close', (code) => {
            clearTimeout(timer);
            resolve(code);
        });
        clientC.once('error', () => {});
    });
    const thirdRejected = thirdCloseCode === 4001;
    console.log(`      Mã đóng của client thứ 3: ${thirdCloseCode} (kỳ vọng 4001)`);

    // -------------------------------------------------------------------------
    // BƯỚC 5: Đóng A -> B phải nhận được tin nhắn peer_left
    // -------------------------------------------------------------------------
    console.log(`[5/5] Đóng client A -> kiểm tra B nhận peer_left...`);
    const waitPeerLeftPromise = new Promise((resolve) => {
        if (peerLeftReceived) {
            resolve();
        } else {
            resolvePeerLeft = resolve;
        }
    });
    clientA.close(1000, 'test_done');
    await Promise.race([waitPeerLeftPromise, sleep(2500)]);
    console.log(`      B nhận peer_left: ${peerLeftReceived}`);

    try { clientB.close(1000, 'test_done'); } catch (_) {}

    // -------------------------------------------------------------------------
    // ĐÁNH GIÁ KẾT QUẢ TỔNG HỢP
    // -------------------------------------------------------------------------
    const failures = [];
    if (!statesInOrder) {
        failures.push(`Gói state không đủ hoặc sai thứ tự (nhận ${receivedStateSeqs.length}/${STATE_COUNT})`);
    }
    if (!(stateStats.avg < 20)) {
        failures.push(`Độ trễ trung bình gói state quá cao: ${stateStats.avg.toFixed(2)} ms (>= 20 ms)`);
    }
    if (framePct < 95) {
        failures.push(`Tỷ lệ nhận khung hình nhị phân thấp: ${framePct.toFixed(1)}% (< 95%)`);
    }
    if (!pongOk) {
        failures.push('Không nhận được gói pong phản hồi từ server');
    }
    if (!thirdRejected) {
        failures.push(`Client thứ 3 không bị từ chối với mã 4001 (nhận mã ${thirdCloseCode})`);
    }
    if (!peerLeftReceived) {
        failures.push('Client B không nhận được sự kiện peer_left sau khi A đóng kết nối');
    }

    console.log('');
    if (failures.length === 0) {
        console.log('✅ TẤT CẢ KIỂM THỬ WEBSOCKET PVP ĐỀU ĐẠT!');
        process.exit(0);
    } else {
        console.error('❌ KIỂM THỬ THẤT BẠI:');
        for (const f of failures) {
            console.error(`   - ${f}`);
        }
        process.exit(1);
    }
}

// Timeout bảo vệ toàn cục tránh treo tiến trình nếu server chưa bật
const globalGuard = setTimeout(() => {
    console.error('❌ Hết thời gian kiểm thử (quá 30 giây). Hãy kiểm tra server đã chạy tại localhost:3000 chưa.');
    process.exit(1);
}, 30000);
globalGuard.unref();

run().catch((err) => {
    console.error(`❌ Lỗi khi chạy kiểm thử: ${err.message}`);
    process.exit(1);
});
