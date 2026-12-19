import { WebSocket } from 'k6/websockets';
import { Counter, Trend } from 'k6/metrics';
import { sleep } from 'k6';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'ws://localhost:8080/ws/chat';
const RUN = __ENV.RUN || '1';
const SEND_EVERY_MS = 5000;
const SESSION_MS = 10 * 60 * 1000;

const latency = new Trend('chat_e2e_latency', true);
const reconnectTime = new Trend('chat_reconnect_time', true);
const sent = new Counter('chat_messages_sent');
const echoed = new Counter('chat_messages_echoed');
const delivered = new Counter('chat_messages_delivered');
const serverErrors = new Counter('chat_server_errors');
const unexpectedCloses = new Counter('chat_unexpected_closes');

export const options = {
    scenarios: {
        chat: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '1m', target: 500 },
                { duration: '2m', target: 500 },
                { duration: '1m', target: 1000 },
                { duration: '3m', target: 1000 },
                { duration: '1m', target: 0 },
            ],
            gracefulRampDown: '10s',
        },
    },
    thresholds: {
        chat_e2e_latency: ['p(95)<500', 'p(99)<1000'],
        chat_server_errors: ['count==0'],
    },
};

// Module-level variables belong to one virtual user and survive between iterations.
let droppedAt = null;

function userName(vuId) {
    return `r${RUN}u${vuId}`;
}

export default function () {
    const vuId = exec.vu.idInTest;
    const me = userName(vuId);
    const partner = userName(vuId % 2 === 1 ? vuId + 1 : vuId - 1);

    if (droppedAt !== null) {
        sleep(0.2); // small pause so a failed reconnect does not spin
    }

    const ws = new WebSocket(`${BASE_URL}?username=${me}`);
    let sendTimer;
    let sessionTimer;
    let closedByMe = false;

    ws.addEventListener('open', () => {
        if (droppedAt !== null) {
            reconnectTime.add(Date.now() - droppedAt);
            droppedAt = null;
        }
        sendTimer = setInterval(() => {
            ws.send(JSON.stringify({ to: partner, text: String(Date.now()) }));
            sent.add(1);
        }, SEND_EVERY_MS);
        sessionTimer = setTimeout(() => {
            closedByMe = true;
            ws.close();
        }, SESSION_MS);
    });

    ws.addEventListener('message', (event) => {
        const msg = JSON.parse(event.data);
        if (msg.error) {
            serverErrors.add(1);
        } else if (msg.from === me) {
            latency.add(Date.now() - Number(msg.text));
            echoed.add(1);
        } else if (msg.from === partner) {
            delivered.add(1);
        }
    });

    ws.addEventListener('close', () => {
        clearInterval(sendTimer);
        clearTimeout(sessionTimer);
        if (!closedByMe) {
            unexpectedCloses.add(1);
            if (droppedAt === null) {
                droppedAt = Date.now();
            }
        }
    });
}