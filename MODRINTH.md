# Musix

---

> **Server-specific mod** — made for the instruments on **PlanetEarth Server (`planetearth.kr`)**. It is not meant for other servers.

> **서버 전용 모드** — **PlanetEarth Server (`planetearth.kr`)** 의 악기를 위해 만든 모드입니다. 다른 서버에서의 사용은 지원하지 않습니다.

---
[![License: CC BY-NC-SA 4.0](https://img.shields.io/badge/License-CC%20BY--NC--SA%204.0-lightgrey.svg)](https://creativecommons.org/licenses/by-nc-sa/4.0/)
![Minecraft](https://img.shields.io/badge/Minecraft-1.20--1.21.5-brightgreen)
![Fabric](https://img.shields.io/badge/Loader-Fabric-orange)
![Client](https://img.shields.io/badge/Side-Client%20only-blue)
![Version](https://img.shields.io/badge/Version-v6.0.0-blueviolet)

---

## English

**Musix** is a client-side Fabric mod that lets you play PlanetEarth's chest-GUI based instruments (`악기 - 하프`, `악기 - 베이스(드럼)`, ...) with your **keyboard**, **mouse** or a **MIDI device**. Press a key — the mod clicks the corresponding slot — the server plugin plays the note.

### Features

- **Instrument skins** *(v5.9.0)* — instrument chests open as a pixel-art instrument you can also play with the mouse. 13 melodic instruments, drums and a default piano
- **Keyboard input** — works automatically when the chest title starts with `음악` or `악기`
- **MIDI input** — connect a USB MIDI keyboard or pad and play directly
- **Named key presets** *(v5.8.0)* — save key layouts under a name and switch them from the bar at the top of the instrument screen
- **Settings button** *(v6.0.0)* — open the settings from the instrument screen and come back without closing the chest
- **Free key binding** — up to three keys per note, combos with 10 modifier keys, and one key can play several notes at once
- **Volume control** *(v5.3.0)* — arrow keys, clicks outside the instrument, or `Tab + number`
- **MIDI volume learn** *(v5.10.0)* — assign a pad, knob, wheel or pitch bend to the volume
- **Auto-mapping** — slots align to the chest when you open it. Applied only if every note name matches, with a backup of the previous mapping
- **Mapping slots** — save, export and import your whole mapping
- **Statistics screen** — notes per minute, TOP 5 notes, session totals
- **Settings are kept** between restarts, with **Lunar Client** in mind

In-game menus are in Korean. The Korean names are included below.

### Usage

1. Install the jar matching your Minecraft version in your `mods/` folder (Fabric Loader + Fabric API required)
2. Join **PlanetEarth Server** (`planetearth.kr`)
3. Open an instrument chest (e.g. `악기 - 하프`) — the instrument screen appears and slots align automatically
4. Play with the keyboard, mouse or MIDI device
5. Close the chest and press **`\`** (backslash) to open the Musix menu

| Menu | What it does |
|---|---|
| 키 설정 (Keys) | Left-click a key to change it, right-click to clear it, ESC to restore the default |
| 키 프리셋 (Key presets) | Create, rename, switch and delete presets |
| 매핑 슬롯 (Mapping slots) | Save, load, export and import mappings |
| 고급 설정 (Advanced) | Skins, auto-mapping, velocity, low-key auto-align, out-of-range notes |
| MIDI | Turn MIDI on and connect a device |
| MIDI 음량 (MIDI volume) | Click an action, then move the pad or knob you want to use for it |
| 통계 (Statistics) | Your playing statistics |

### Default key layout (49 notes, F#2 – F#6)

| Row    | Keys                       | Natural notes  | Sharps (with Space) |
|--------|----------------------------|----------------|---------------------|
| 1 row  | `` ` 1 2 3 ``              | G2 → B2        | F#, G#, A#       |
| Q row  | `Q W E R U I O`            | C3 → B3        | C#, D#, F#, G#, A# |
| A row  | `A S D F J K L`            | C4 → B4        | C#, D#, F#, G#, A# |
| Z row  | `Z X C V M , .`            | C5 → B5        | C#, D#, F#, G#, A# |
| extra  | `7 8 9 0`                  | C6 → F6        | C#, D#, F#       |

> Sharps are in the same octave as the natural notes in that row, and are played with **`Space + key`** (F#2 is `` Space + ` ``). Everything can be rebound in the menu.

### Drum layout (used when the title contains `드럼`)

|      | Bass | Hi-hat | Snare |
|------|------|--------|-------|
| Low  | `1`  | `2`    | `3`   |
| Mid  | `Q`  | `W`    | `E`   |
| High | `A`  | `S`    | `D`   |

Cymbal low / mid / high: `Z` `X` `C`

### Volume

Works while an instrument is open.

| Input | Action |
|---|---|
| `↑` / `↓` | Volume up / down (hold to repeat) |
| Left / right click outside the instrument | Volume up / down |
| `Tab + 1` ~ `Tab + 9`, `Tab + 0` | Set volume 1 ~ 10 |

- Opening an instrument sets the volume to 8. You can turn this off in 고급 설정.
- 9 and 10 make the sound reach further, not louder.
- The volume shown in the mod is an estimate, because the server does not report the real value.

### MIDI

- **Menu → MIDI** — pick your device. It reconnects automatically on the next launch
- **Transpose** by up to ±24 semitones from **키 설정**
- Keys below the playable range shift the transpose value up by whole octaves automatically
- Remaining out-of-range notes are folded into range by octaves, or skipped if you turn on **범위 밖 음 무시** *(v5.8.0)*
- **Velocity to volume** *(v5.8.0, off by default)* — the harder you play, the louder the note
- MIDI input is for melodic instruments, not drums

### Compatibility

| File | Minecraft | Java |
|---|---|---|
| `musix-mc1.20.1` | 1.20 – 1.20.1 | 17+ |
| `musix-mc1.20.4` | 1.20.2 – 1.20.4 | 17+ |
| `musix-mc1.20.6` | 1.20.5 – 1.20.6 | 21+ |
| `musix-mc1.21.1` | 1.21 – 1.21.5 | 21+ |

- Fabric Loader 0.15+ and Fabric API
- Instrument skins need 1.20 – 1.21.1. On 1.21.2 – 1.21.5 the regular chest screen is used
- License: **CC-BY-NC-SA-4.0**

### Source & Issues

- GitHub: <https://github.com/cerbagge/Mod-Musix>
- Issues / suggestions: please file on GitHub

---

## 한국어

**Musix** 는 PlanetEarth 서버의 상자 GUI 기반 악기 (`악기 - 하프`, `악기 - 베이스(드럼)` 등) 를 **키보드**, **마우스**, **MIDI 장치** 로 연주할 수 있게 해주는 클라이언트용 Fabric 모드입니다. 키를 누르면 모드가 해당 슬롯을 클릭하고, 서버 플러그인이 음을 재생합니다.

### 주요 기능

- **악기 스킨** *(v5.9.0)* — 악기 상자가 픽셀 아트 악기 화면으로 열리며 마우스로도 연주할 수 있습니다. 멜로디 악기 13종, 드럼, 기본 피아노 제공
- **키보드 연주** — 상자 제목이 `음악` 또는 `악기` 로 시작하면 자동으로 작동
- **MIDI 연주** — USB MIDI 키보드나 패드를 연결해서 바로 연주
- **키 프리셋** *(v5.8.0)* — 키 배치에 이름을 붙여 저장하고, 악기 화면 상단에서 바로 전환
- **설정 이동 버튼** *(v6.0.0)* — 악기 화면에서 상자를 닫지 않고 설정으로 갔다가 돌아오기
- **자유로운 키 설정** — 음마다 키를 3개까지 지정, 조합키 10종 지원, 한 키로 여러 음 동시 연주
- **음량 조절** *(v5.3.0)* — 방향키, 악기 바깥 클릭, `Tab + 숫자`
- **MIDI 음량 학습** *(v5.10.0)* — 패드, 노브, 휠, 피치벤드를 음량 조절에 연결
- **자동 매핑** — 상자를 열면 슬롯 위치를 자동으로 맞춥니다. 모든 음 이름이 일치할 때만 적용하고 이전 매핑은 백업합니다
- **매핑 슬롯** — 전체 매핑을 저장하고 내보내거나 가져오기
- **통계 화면** — 분당 입력, TOP 5 음, 세션 기록
- **설정 자동 저장** — **Lunar Client** 사용을 고려해 제작

### 사용 방법

1. 자신의 Minecraft 버전에 맞는 jar 를 `mods/` 폴더에 설치 (Fabric Loader + Fabric API 필수)
2. **PlanetEarth 서버** 접속 (`planetearth.kr`)
3. 악기 상자 (예: `악기 - 하프`) 열기 → 악기 화면이 나타나고 슬롯이 자동으로 정렬
4. 키보드, 마우스, MIDI 장치로 연주
5. 상자를 닫고 **`\`** (backslash) 를 누르면 Musix 메뉴가 열림

| 메뉴 | 기능 |
|---|---|
| 키 설정 | 키를 좌클릭하면 변경, 우클릭하면 해제, 변경 중 ESC 를 누르면 기본값 |
| 키 프리셋 | 프리셋 만들기, 이름 변경, 전환, 삭제 |
| 매핑 슬롯 | 매핑 저장, 불러오기, 내보내기, 가져오기 |
| 고급 설정 | 악기 스킨, 자동 매핑, 건반 세기, 낮은 건반 자동 정렬, 범위 밖 음 |
| MIDI | MIDI 켜기, 장치 연결 |
| MIDI 음량 | 동작을 누른 뒤 사용할 패드나 노브를 움직이면 연결 |
| 통계 | 연주 기록 확인 |

### 기본 키 배치 (49 음, F#2 ~ F#6)

| 줄    | 키                          | 본음 (단독)      | 반음 (Space + 키)   |
|-------|-----------------------------|------------------|---------------------|
| 1 줄  | `` ` 1 2 3 ``              | G2 → B2          | F#, G#, A#       |
| Q 줄  | `Q W E R U I O`            | C3 → B3          | C#, D#, F#, G#, A# |
| A 줄  | `A S D F J K L`            | C4 → B4          | C#, D#, F#, G#, A# |
| Z 줄  | `Z X C V M , .`            | C5 → B5          | C#, D#, F#, G#, A# |
| 추가  | `7 8 9 0`                  | C6 → F6          | C#, D#, F#       |

> 반음 (`#`) 은 같은 줄의 본음과 같은 옥타브이며, **`Space + 키`** 조합으로 연주합니다 (F#2 는 `` Space + ` ``). 모든 키는 메뉴에서 바꿀 수 있습니다.

### 드럼 키 배치 (제목에 `드럼` 이 들어간 상자)

|        | 베이스 | 하이햇 | 스네어 |
|--------|--------|--------|--------|
| 낮은음 | `1`    | `2`    | `3`    |
| 중간음 | `Q`    | `W`    | `E`    |
| 높은음 | `A`    | `S`    | `D`    |

심벌 낮은음 / 중간음 / 높은음: `Z` `X` `C`

### 음량 조절

악기가 열려 있을 때 작동합니다.

| 입력 | 동작 |
|---|---|
| `↑` / `↓` | 음량 올리기 / 내리기 (누르고 있으면 반복) |
| 악기 바깥 좌클릭 / 우클릭 | 음량 올리기 / 내리기 |
| `Tab + 1` ~ `Tab + 9`, `Tab + 0` | 음량 1 ~ 10 지정 |

- 악기를 열면 음량이 8 로 맞춰집니다. 고급 설정에서 끌 수 있습니다.
- 9 와 10 은 소리가 커지는 것이 아니라 들리는 거리가 멀어집니다.
- 서버가 실제 음량을 알려주지 않으므로 모드에 표시되는 음량은 추정치입니다.

### MIDI

- **메뉴 → MIDI** 에서 장치를 선택합니다. 다음 실행 때 자동으로 다시 연결합니다
- **키 설정** 에서 최대 ±24 반음까지 **이조** 가능
- 연주 범위보다 낮은 건반을 누르면 이조 값이 옥타브 단위로 자동 조정됩니다
- 그래도 범위를 벗어난 음은 옥타브 단위로 옮겨 연주하며, **범위 밖 음 무시** *(v5.8.0)* 를 켜면 소리 내지 않습니다
- **건반 세기로 음량 조절** *(v5.8.0, 기본 꺼짐)* — 세게 칠수록 소리가 커집니다
- MIDI 연주는 멜로디 악기용이며 드럼은 지원하지 않습니다

### 호환

| 파일 | Minecraft | Java |
|---|---|---|
| `musix-mc1.20.1` | 1.20 ~ 1.20.1 | 17 이상 |
| `musix-mc1.20.4` | 1.20.2 ~ 1.20.4 | 17 이상 |
| `musix-mc1.20.6` | 1.20.5 ~ 1.20.6 | 21 이상 |
| `musix-mc1.21.1` | 1.21 ~ 1.21.5 | 21 이상 |

- Fabric Loader 0.15 이상, Fabric API 필요
- 악기 스킨은 1.20 ~ 1.21.1 에서 표시되며, 1.21.2 ~ 1.21.5 에서는 기본 상자 화면을 사용합니다
- 라이센스: **CC-BY-NC-SA-4.0**

### 소스 및 이슈

- GitHub: <https://github.com/cerbagge/Mod-Musix>
- 이슈 / 건의: GitHub Issues 로 부탁드립니다

---

## License

This work is licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).
이 작업물은 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) 라이센스를 따릅니다.
