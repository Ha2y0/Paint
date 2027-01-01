Minecraft Paper 서버에서 그림판 기능을 제공하는 플러그인입니다.

## 목차

- [주요 기능](#주요-기능)
- [스크린샷](#스크린샷)
- [요구 사항](#요구-사항)
- [플레이어 사용법](#플레이어-사용법)
- [도구](#도구)
- [색상 팔레트](#색상-팔레트)
- [저장과 갤러리](#저장과-갤러리)
- [전시](#전시)
- [운영 모드](#운영-모드)
- [명령어](#명령어)
- [권한](#권한)
- [설정](#설정)
- [저장 구조](#저장-구조)
- [References](#references)
- [개발자 API](#개발자-api)

## 주요 기능

- 지도 기반 캔버스 생성 및 그림 그리기
- 발광 아이템 액자로 캔버스, 갤러리, 팔레트, 조작판의 조명 차이 최소화 (월드 전시는 기본 아이템 액자 사용)
- 연필, 지우개, 스프레이, 페인트 통, 스포이드, 도형 도구 제공
- RGB 색상 팔레트와 브러시 크기 조절
- 레이어 기반 편집 데이터 저장
- 그림 PNG로 저장, 내 갤러리에서 다시 불러오기
- 저장한 그림을 벽, 바닥, 천장에 전시
- 자유 설치 모드와 관리자 지정 수동 스테이션 모드 지원

## 스크린샷

### 메인 메뉴

<img width="2560" height="1440" alt="2026-07-01_01 30 32" src="https://github.com/user-attachments/assets/869b9384-b38d-4120-a5ec-dc8a5bea4542" />

### 캔버스 설치 프리뷰

<img width="2560" height="1440" alt="2026-07-01_01 31 22" src="https://github.com/user-attachments/assets/a4740925-78af-49ec-b94d-43f2a255f298" />
<img width="2560" height="1440" alt="2026-07-01_01 31 52" src="https://github.com/user-attachments/assets/c08d6665-b5ed-4850-9472-17730ea0c10d" />

### 그림 그리기

<img width="2560" height="1440" alt="2026-07-01_01 37 00" src="https://github.com/user-attachments/assets/260136a9-5e8e-4231-8b23-9b3a499db87d" />

### 색상 팔레트

<img width="2560" height="1440" alt="2026-07-01_01 37 57" src="https://github.com/user-attachments/assets/a3185aa1-a8e9-4f46-bec8-bea0864bc908" />

### 갤러리

<img width="2560" height="1440" alt="2026-07-01_01 38 37" src="https://github.com/user-attachments/assets/8ac488bc-2969-4434-8817-a10bc00ad75b" />

### 작품 전시
(전시 버튼 우클릭은 작품 전시, 전시 버튼 좌클릭은 테두리 설정)
<img width="2560" height="1440" alt="2026-07-01_01 39 47" src="https://github.com/user-attachments/assets/3e64383a-3e4d-466d-8d8e-eb8ce8a55790" />
<img width="2560" height="1440" alt="2026-07-01_01 40 00" src="https://github.com/user-attachments/assets/78e8fd06-68ce-4685-a0d4-57e20b7117a5" />
<img width="2560" height="1440" alt="2026-07-01_01 40 15" src="https://github.com/user-attachments/assets/6b1894a1-c1fd-43e2-9c32-8e70711ca629" />

### display-rgb-mode: true일 때의 전시 상태 (쉐이더 상태에서 동작 X)
<img width="854" height="480" alt="image" src="https://github.com/user-attachments/assets/879f23f9-265a-4196-9959-d927809ce43c" />
<img width="854" height="480" alt="image" src="https://github.com/user-attachments/assets/0a67ecc8-ef55-4320-b8e8-29ed64e90fd0" />

### display-rgb-mode: false일 때의 전시 상태 (쉐이더 상태에서 동작 O)
<img width="854" height="480" alt="image" src="https://github.com/user-attachments/assets/2c0a1adb-3cae-4ecf-9cb0-6ea02c4fa9ee" />
<img width="854" height="480" alt="image" src="https://github.com/user-attachments/assets/b999ba54-ae4b-4ae0-81ec-a762cd5a09d4" />

## 요구 사항

| 항목 | 요구 사항 |
| --- | --- |
| 서버 | Paper 1.21 이상 |
| 플러그인 파일 | `Paint.jar` |

## 플레이어 사용법

일반 플레이어는 기본적으로 `/paint`만 사용합니다.

```text
/paint
```

`/paint`를 입력하면 Paint 메인 메뉴가 열립니다. 메뉴에서 새 캔버스, 내 갤러리, 그림 전시 같은 기능을 선택할 수 있습니다.

기본 흐름은 다음과 같습니다.

1. `/paint`로 메인 메뉴를 엽니다.
2. 새 캔버스를 선택합니다.
3. 보이는 프리뷰를 확인하고 원하는 위치에 캔버스를 설치합니다.
4. 지급된 도구를 사용해 그림을 그립니다.
5. 색상 팔레트로 색상과 브러시 크기를 조절합니다.
6. 저장 버튼으로 그림을 저장합니다.
7. 갤러리에서 저장한 그림을 다시 열거나 전시합니다.

도구를 들고 있을 때 `F` 키를 누르면 기본 도구와 고급 도구가 전환됩니다.

## 도구

모든 Paint 도구 아이템은 방패로 지급됩니다. 도구는 기본 도구와 고급 도구로 나뉩니다.

### 기본 도구

| 슬롯 | 도구 | 설명 |
| --- | --- | --- |
| 1 | 색상 팔레트 | 색상과 브러시 크기를 선택합니다. |
| 2 | 연필 | 우클릭을 누르고 있으면 현재 색상으로 그립니다. |
| 3 | 지우개 | 우클릭을 누르고 있으면 픽셀을 지웁니다. |
| 4 | 스프레이 | 우클릭을 누르고 있으면 흩뿌리듯 그립니다. |
| 5 | 페인트 통 | 닫힌 영역을 현재 색상으로 채웁니다. |
| 6 | 스포이드 | 캔버스의 색상을 가져옵니다. |
| 7 | 전체 지우기 | 내 캔버스를 비웁니다. |
| 8 | 실행 취소 | 이전 작업을 되돌립니다. |
| 9 | 다시 실행 | 되돌린 작업을 다시 실행합니다. |

### 고급 도구

| 슬롯 | 도구 | 설명 |
| --- | --- | --- |
| 1 | 직선 | 드래그해서 직선을 그립니다. |
| 2 | 사각형 | 드래그해서 사각형 테두리를 그립니다. |
| 3 | 채운 사각형 | 드래그해서 사각형을 채웁니다. |
| 4 | 삼각형 | 드래그해서 삼각형 테두리를 그립니다. |
| 5 | 채운 삼각형 | 드래그해서 삼각형을 채웁니다. |
| 6 | 원/타원 | 드래그해서 원 또는 타원 테두리를 그립니다. |
| 7 | 채운 원/타원 | 드래그해서 원 또는 타원을 채웁니다. |
| 8 | 선택 이동 | 영역을 선택한 뒤 다시 드래그해서 옮깁니다. |

## 색상 팔레트 (레거시)

이 레거시모드의 팔레트는 지도 화면으로 열립니다.

### 손 팔레트 (기본)

팔레트 아이템을 손에 들면 눈앞에 색상판이 뜹니다. 바라보고 우클릭해서 색상, 밝기, 최근에 쓴 색, 붓 크기를 고릅니다.

### 팔레트 모드 전환

관리자가 `/paint legacy palette`를 입력하면 월드에 설치하는 팔레트로 바뀝니다. 다시 입력하면 손 팔레트로 돌아옵니다.

- 팔레트 도구를 사용하면 색상 팔레트를 열 수 있습니다.
- 팔레트 설치가 필요한 상황에서는 캔버스 설치처럼 프리뷰가 먼저 표시됩니다.
- 팔레트 프리뷰는 플레이어 기준 5칸 앞에 표시됩니다.
- 설치된 팔레트는 주변 플레이어에게도 보이지만 소유자만 조작할 수 있습니다.

## 저장과 갤러리

그림은 PNG 이미지와 편집용 레이어 데이터로 저장됩니다.

저장된 그림은 갤러리에서 확인할 수 있습니다.

- 내 그림 목록 조회
- 그림 검색
- 저장한 그림 다시 불러오기
- 그림 전시
- 그림 삭제

갤러리에서 그림을 삭제할 때는 실수 방지를 위해 삭제 버튼을 두 번 눌러야 합니다.

## 전시

저장한 그림은 월드에 전시할 수 있습니다.

- 벽, 바닥, 천장에 전시할 수 있습니다.
- 설치 가능한 상태는 파란색 프리뷰로 표시됩니다.
- 설치 불가능한 상태는 빨간색 프리뷰로 표시됩니다.
- 기본 전시 거리는 10칸입니다.
- `map-render.display-rgb-mode`가 `true`이면 리소스팩 기반 RGB 표현을 사용합니다.
- `map-render.display-rgb-mode`가 `false`이면 Oklab 기반으로 마인크래프트 기본 지도 색상에 맞춰 전시합니다.

전시품 제거 모드는 다음 명령어로 시작합니다.

```text
/paint exhibits remove
```

일반 플레이어는 자신이 만든 전시품만 삭제할 수 있고, `paint.admin` 권한이 있는 플레이어는 모든 전시품을 삭제할 수 있습니다.

## 운영 모드

Paint는 자유 모드와 수동 모드를 지원합니다.

### 자유 모드

`config.yml`에서 `free-mode: true`일 때 사용하는 기본 모드입니다.

```yaml
free-mode: true
```

자유 모드에서는 플레이어가 `/paint` 메뉴를 열고 직접 캔버스, 팔레트, 전시 위치를 설치합니다.

그림이 있는 캔버스를 사용하다 접속을 종료하면 그림은 갤러리에 등록되지 않고 플레이어별 자유 모드 임시본으로 저장되며, 설치한 캔버스와 작업 UI는 월드에서 철거됩니다. 다음 접속 때 임시본 안내가 표시되고, 새 그림판을 선택하면 기존 크기로 캔버스를 설치한 뒤 전체 레이어와 편집 상태를 복원합니다.

완성 저장이 성공하면 자유 모드 임시본은 삭제됩니다. 새 그림을 시작하려면 메인 패널의 캔버스 제거를 두 번 누르거나 `/paint remove`로 임시본을 삭제합니다. 빈 캔버스로 접속을 종료한 경우에는 임시본을 남기지 않습니다.

### 수동 모드

`config.yml`에서 `free-mode: false`일 때 사용하는 모드입니다.

```yaml
free-mode: false
```

수동 모드에서는 관리자가 미리 캔버스, 갤러리, 조작판, 팔레트 위치를 지정합니다. 네 위치가 모두 등록되어야 자리를 사용할 수 있으며, 일반 플레이어는 관리자가 설치한 자리에서만 그림을 그리고 저장합니다.

수동 모드에서 일반 플레이어는 지정된 그림판을 우클릭해서 작업을 시작해야 합니다. `paint.admin` 권한이 있는 관리자는 `/paint` 전체 메뉴와 자유 캔버스 기능을 포함한 모든 관리자 명령을 사용할 수 있습니다.

이 때, 캔버스 위치 정보는 `plugins/Paint/manual-stations.yml`에 저장됩니다.

수동 조작판에는 완성 저장, 임시저장, 작업 종료 버튼이 표시됩니다. 임시저장 버튼을 누르거나 그림을 그리던 중 접속을 종료하면 그림은 갤러리에 등록되지 않고 해당 자리와 플레이어의 임시본으로 보관되며, 월드의 캔버스는 빈 화면으로 돌아갑니다. 같은 플레이어가 같은 캔버스를 다시 우클릭하면 레이어를 포함한 임시본을 불러옵니다. 완성 저장이나 작업 종료가 완료되면 해당 임시본은 삭제됩니다.

| 수동 조작판 버튼 | 아이콘 | 동작 |
| --- | --- | --- |
| 완성 저장 | 플로피디스크 | 그림 이름을 입력해 갤러리에 저장하고 작업을 종료합니다. 기존 임시본은 삭제됩니다. |
| 임시저장 | 뒤로가기 화살표 | 갤러리에는 등록하지 않고 자리와 플레이어별 임시본으로 보관한 뒤 작업을 종료합니다. |
| 작업 종료 | 휴지통 | 두 번 눌러 확정하면 현재 그림과 임시본을 삭제하고 작업을 종료합니다. |

수동 자리를 사용하는 동안 팔레트 도구로 팔레트 보드를 제거하거나 다른 위치에 다시 설치할 수 없습니다. 색상과 브러시 크기는 관리자가 지정한 고정 팔레트에서 그대로 선택할 수 있습니다.

## 명령어

`free-mode: true`인 자유 모드에서는 일반 플레이어가 `/paint` 메뉴와 자유 캔버스 명령을 사용할 수 있습니다. `free-mode: false`인 수동 모드에서는 일반 플레이어의 `/paint` 명령이 차단되지만, `paint.admin` 권한이 있는 관리자는 전체 메뉴와 모든 관리자 명령을 사용할 수 있습니다.

| 명령어 | 사용 모드 | 설명 |
| --- | --- | --- |
| `/paint` | 자유 모드 | Paint 메인 메뉴를 엽니다. 이미 열려 있으면 현재 위치로 다시 소환합니다. |
| `/paint new [너비] [높이]` | 자유 모드 | 새 캔버스 설치 프리뷰를 시작합니다. |
| `/paint clear` | 자유 모드 | 현재 캔버스를 비웁니다. |
| `/paint remove` | 자유 모드 | 현재 캔버스와 자유 모드 임시본을 제거합니다. |
| `/paint save [이름]` | 자유 모드 | 현재 캔버스를 PNG 그림으로 저장합니다. |
| `/paint list` | 자유 모드 | 저장한 그림 목록을 엽니다. |
| `/paint show` | 자유 모드 | 저장한 그림 전시 흐름을 시작합니다. |
| `/paint gallery <플레이어명>` | 전체 모드 · 관리자 | 해당 플레이어의 갤러리를 엽니다. |
| `/paint brush <크기>` | 자유 모드 | 브러시 반지름을 변경합니다. |
| `/paint color <색상>` | 자유 모드 | 등록된 팔레트 색상으로 현재 색상을 바꿉니다. |
| `/paint exhibits reload` | 전체 모드 · 관리자 | 전시품 데이터를 다시 불러옵니다. |
| `/paint exhibits remove` | 전체 모드 · 관리자 | 바라보고 있는 전시품을 제거하는 모드에 들어갑니다. |

### 레거시모드 명령어

`paint.admin` 권한이 필요합니다. 입력할 때마다 예전 화면(레거시)과 새 화면이 바뀝니다. 이는 서버 전체에 적용됩니다.

| 명령어 | 바뀌는 것 |
| --- | --- |
| `/paint legacy` | 아래 네 가지 모두 |
| `/paint legacy palette` | 팔레트 |
| `/paint legacy gallery` | 갤러리 |
| `/paint legacy layer` | 레이어 판 |
| `/paint legacy menu` | 메뉴 |

### 수동 자리 지정 명령어

| 명령어 | 설명 |
| --- | --- |
| `/paint station <번호>` | 해당 번호의 자리를 핫바 도구로 만들거나 편집합니다. |
| `/paint station canvas <번호> <너비> <높이>` | 해당 번호의 캔버스 설치 프리뷰를 시작합니다. |
| `/paint station gallery <번호>` | 해당 번호의 갤러리 설치 프리뷰를 시작합니다. |
| `/paint station control <번호> [horizontal|vertical]` | 해당 번호의 조작판 설치 프리뷰를 시작합니다. |
| `/paint station palette <번호>` | 해당 번호의 팔레트 설치 프리뷰를 시작합니다. |
| `/paint station list` | 등록된 수동 자리 목록을 봅니다. |
| `/paint station remove <번호>` | 해당 번호의 수동 자리를 삭제하고 설치된 캔버스 블록은 복구합니다. |

캔버스 크기는 명령어 기준 1x1부터 10x10까지 지정할 수 있습니다.

#### 자리 편집 모드

`/paint station <번호>`를 입력하면 핫바에 편집 도구가 나옵니다. 휠로 칸을 고르고 우클릭으로 놓습니다. 이미 놓은 것은 다시 놓아 옮길 수 있습니다.

| 슬롯 | 도구 | 설명 |
| --- | --- | --- |
| 1 | 캔버스 | 웅크리고 휠을 돌리면 크기가 바뀝니다. |
| 2 | 조작판 | 웅크리고 휠을 돌리면 가로와 세로가 바뀝니다. |
| 3 | 갤러리 | 갤러리가 열릴 위치입니다. |
| 4 | 팔레트 | 설치형 팔레트를 쓸 때 세워 줄 위치입니다. |
| 8 | 전체 삭제 | 두 번 누르면 그 번호를 모두 지웁니다. |
| 9 | 나가기 | 편집을 끝냅니다. |

## 권한

| 권한 | 기본값 | 설명 |
| --- | --- | --- |
| `paint.use` | 모든 유저 | `/paint` 사용 권한입니다. |
| `paint.admin` | OP | 관리자 명령어, 수동 자리 설정, 다른 플레이어 갤러리 조회 권한입니다. |

## 설정

기본 설정 파일은 `plugins/Paint/config.yml`입니다.

```yaml
map-render:
  canvas-rgb-mode: true
  display-rgb-mode: false
  observer-distance: 64.0

free-mode: true
```

| 설정 | 기본값 | 설명 |
| --- | --- | --- |
| `map-render.canvas-rgb-mode` | `true` | 그림을 그리는 캔버스에서 리소스팩 기반 RGB 색상 표현을 사용합니다. |
| `map-render.display-rgb-mode` | `false` | 저장한 그림을 전시할 때 리소스팩 기반 RGB 색상 표현을 사용합니다. `false`면 Oklab 기반 기본 지도 색상으로 변환합니다. |
| `map-render.observer-distance` | `64.0` | 캔버스 소유자와 편집자를 제외한 일반 관람자에게 실시간 지도 갱신을 전송할 최대 거리입니다. |
| `map-render.direct-frame-updates` | `false` | 캔버스를 바뀔 때만 직접 보냅니다. Paper 26.3에서 `observer-distance`가 `0`일 때만 작동합니다. |
| `free-mode` | `true` | `true`면 자유 설치 모드, `false`면 수동 모드입니다. |

갤러리, 조작 패널, 캔버스, 팔레트, 전시에서 사용하는 지도는 `transient-map-pool.yml`에 기록된 지도 ID를 재사용합니다. 화면을 새로 열거나 캔버스와 팔레트를 다시 설치하고 전시를 다시 불러올 때 기존의 빈 슬롯을 우선 사용하며, 동시 사용량이 기존 풀보다 많을 때만 풀이 확장됩니다. 이 기능은 기존에 생성된 `world/data/map_*.dat` 파일을 자동으로 삭제하지 않습니다.

## 저장 구조

플러그인 데이터는 서버의 `plugins/Paint` 아래에 저장됩니다.

```text
plugins/Paint/
├─ config.yml
├─ exhibits.yml
├─ manual-stations.yml
├─ transient-map-pool.yml
├─ free-drafts/
│  └─ <플레이어-UUID>.draft.dat
├─ manual-drafts/
│  └─ <자리-플레이어>.draft.dat
└─ artworks/
   ├─ metadata/
   │  └─ <플레이어명>-<UUID>.yml
   └─ images/
      ├─ <플레이어명>-<UUID>/
      │  └─ <그림>.png
      └─ layers/
         └─ <플레이어명>-<UUID>/
            └─ <그림>.layers.dat
```

| 경로 | 설명 |
| --- | --- |
| `config.yml` | 플러그인 기본 설정입니다. |
| `exhibits.yml` | 전시품 위치, 방향, 테두리 정보입니다. |
| `manual-stations.yml` | 수동 자리 모드의 캔버스, 갤러리, 조작판, 팔레트 위치입니다. |
| `legacy.yml` | `/paint legacy`로 고른 화면입니다. |
| `held-inventories` | 도구를 쓰는 동안 보관한 인벤토리입니다. |
| `free-drafts` | 자유 모드 플레이어별 임시 캔버스 레이어 데이터입니다. 갤러리에는 표시되지 않습니다. |
| `manual-drafts` | 수동 자리와 플레이어별 임시 캔버스 레이어 데이터입니다. 갤러리에는 표시되지 않습니다. |
| `artworks/metadata` | 그림 이름, 작가, 크기, 이미지 경로 같은 메타데이터입니다. |
| `artworks/images` | 실제 PNG 그림 파일입니다. |
| `artworks/images/layers` | 편집 복원을 위한 레이어 데이터입니다. |

## References

RGB 지도 렌더링 구현 과정에서 다음 리포지터리를 참고했습니다.

- [biryeongtrain/RGBMapUtils](https://github.com/biryeongtrain/RGBMapUtils)

Paint는 RGBMapUtils를 직접 의존성으로 포함하지 않으며, 별도의 Paper 플러그인으로 구현되어 있습니다.

## 개발자 API

다른 플러그인은 서버에 설치된 Paint 플러그인을 찾아 `PaintService`를 사용할 수 있습니다.

```text
Paint paint = (Paint) Bukkit.getPluginManager().getPlugin("Paint");
PaintService paintService = paint.paintService();
```

### 캔버스 생성

```text
paintService.createCanvas(
        player.getUniqueId(),
        origin,
        facing,
        right,
        5,
        5
);
```

### 캔버스 제거와 초기화

```text
paintService.removeCanvas(player.getUniqueId());
paintService.clearCanvas(player.getUniqueId());
```

### 색상과 브러시

```text
paintService.selectColor(player.getUniqueId(), Color.RED);
paintService.selectedColor(player.getUniqueId());
paintService.brushRadius(player.getUniqueId());
```

### 캔버스 저장

```text
paintService.saveCanvas(player.getUniqueId(), "Round 1");
```

### 이미지 데이터로 그림 저장

```text
paintService.saveArtwork(
        player.getUniqueId(),
        player.getName(),
        "Imported Image",
        width,
        height,
        pixels
);
```

### 유저 그림 목록 조회

```text
List<PaintArtwork> artworks = paintService.artworks(player.getUniqueId());
```

### 그림 전시

```text
paintService.displayArtwork(
        artworkId,
        origin,
        facing,
        right,
        up,
        5,
        5
);
```

### 테두리 포함 전시

```text
paintService.displayArtwork(
        artworkId,
        origin,
        facing,
        right,
        up,
        5,
        5,
        Material.DARK_OAK_PLANKS
);
```

### 전시 제거

```text
paintService.removeExhibit(exhibitId);
```
