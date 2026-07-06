"""
EV Charging Pile Hardware Simulator
===================================
Simulates a real charging pile's behavior via MQTT:
- Heartbeat every 5s
- Charging data every 2s (when charging)
- Responds to start/stop commands
- Supports manual exception triggers (断网 / 过压 / 欠压 / 拔枪)

Usage:
    python pile_simulator.py [PILE_ID]
    Default PILE_ID = P001

Commands during runtime (type in console):
    fault    - Simulate a fault (over-voltage alert)
    offline  - Simulate going offline for 10s
    unplug   - Simulate cable unplug during charging
    reset    - Reset to idle state
"""

import paho.mqtt.client as mqtt
import time
import json
import random
import threading
import sys

BROKER = "broker.emqx.io"
PORT = 1883
PILE_ID = sys.argv[1] if len(sys.argv) > 1 else "P001"

TOPIC_HEARTBEAT = f"evcharging/{PILE_ID}/heartbeat"
TOPIC_DATA = f"evcharging/{PILE_ID}/data"
TOPIC_CMD = f"evcharging/{PILE_ID}/command"
TOPIC_ALERT = f"evcharging/{PILE_ID}/alert"

is_charging = False
is_fault = False
is_offline = False
accumulated_kwh = 0.0

def on_connect(client, userdata, flags, rc):
    print(f"[{PILE_ID}] Connected to MQTT Broker (rc={rc})")
    client.subscribe(TOPIC_CMD)
    print(f"[{PILE_ID}] Listening for commands on: {TOPIC_CMD}")
    print(f"[{PILE_ID}] Type 'fault', 'offline', 'unplug', or 'reset' to simulate events")

def on_message(client, userdata, msg):
    global is_charging
    try:
        payload = json.loads(msg.payload.decode())
    except json.JSONDecodeError:
        print(f"[{PILE_ID}] Invalid command payload")
        return
    cmd = payload.get("cmd")
    print(f"[{PILE_ID}] << Command received: {cmd}")

    if cmd == "start":
        is_charging = True
        print(f"[{PILE_ID}] === CHARGING STARTED ===")
    elif cmd == "stop":
        is_charging = False
        print(f"[{PILE_ID}] === CHARGING STOPPED ===")

def heartbeat_loop(client):
    global is_offline
    while True:
        if is_offline:
            time.sleep(1)
            continue
        if is_fault:
            status = "fault"
        elif is_charging:
            status = "charging"
        else:
            status = "idle"
        payload = {
            "pile_id": PILE_ID,
            "status": status,
            "timestamp": int(time.time())
        }
        client.publish(TOPIC_HEARTBEAT, json.dumps(payload))
        time.sleep(5)

def charging_data_loop(client):
    global accumulated_kwh
    while True:
        if is_charging and not is_fault and not is_offline:
            voltage = round(random.uniform(375.0, 385.0), 1)
            current = round(random.uniform(115.0, 125.0), 1)
            power = round((voltage * current) / 1000, 2)
            # Accumulate kWh (2s interval)
            accumulated_kwh += power * (2 / 3600)
            payload = {
                "pile_id": PILE_ID,
                "voltage": voltage,
                "current": current,
                "power": power,
                "energy": round(accumulated_kwh, 4),
                "timestamp": int(time.time())
            }
            client.publish(TOPIC_DATA, json.dumps(payload))
            print(f"[{PILE_ID}] >> {power} kW | {round(accumulated_kwh, 3)} kWh total")
        time.sleep(2)

def send_alert(client, alert_type, message):
    payload = {
        "pile_id": PILE_ID,
        "type": alert_type,
        "message": message,
        "timestamp": int(time.time())
    }
    client.publish(TOPIC_ALERT, json.dumps(payload))
    print(f"[{PILE_ID}] !! ALERT: {alert_type} - {message}")

def console_input_loop(client):
    global is_charging, is_fault, is_offline, accumulated_kwh
    while True:
        try:
            cmd = input().strip().lower()
        except EOFError:
            break

        if cmd == "fault":
            is_fault = True
            is_charging = False
            send_alert(client, "OVER_VOLTAGE",
                        f"Pile {PILE_ID} detected over-voltage: 425.3V (threshold: 420V)")
        elif cmd == "offline":
            is_offline = True
            send_alert(client, "OFFLINE", f"Pile {PILE_ID} communication lost")
            print(f"[{PILE_ID}] Simulating offline for 10 seconds...")
            def go_back_online():
                global is_offline
                time.sleep(10)
                is_offline = False
                print(f"[{PILE_ID}] Back online.")
            threading.Thread(target=go_back_online, daemon=True).start()
        elif cmd == "unplug":
            if is_charging:
                is_charging = False
                send_alert(client, "CHARGE_INTERRUPTED",
                            f"Pile {PILE_ID} cable disconnected during charging session")
            else:
                print(f"[{PILE_ID}] Not charging, unplug has no effect")
        elif cmd == "reset":
            is_charging = False
            is_fault = False
            is_offline = False
            accumulated_kwh = 0.0
            print(f"[{PILE_ID}] Reset to idle state")
        else:
            print(f"Unknown command: '{cmd}'. Use: fault / offline / unplug / reset")

if __name__ == "__main__":
    client = mqtt.Client()
    client.on_connect = on_connect
    client.on_message = on_message

    print(f"[{PILE_ID}] Connecting to {BROKER}:{PORT}...")
    client.connect(BROKER, PORT, 60)
    client.loop_start()

    threading.Thread(target=heartbeat_loop, args=(client,), daemon=True).start()
    threading.Thread(target=charging_data_loop, args=(client,), daemon=True).start()

    try:
        console_input_loop(client)
    except KeyboardInterrupt:
        print(f"\n[{PILE_ID}] Simulator stopped.")
        client.loop_stop()
