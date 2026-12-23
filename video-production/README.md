# 겨울 카지노 1인칭 영상 만들기

모드의 기계 형상, 놀이판과 화투 텍스처, 충돌 기록으로 플레이어 시점의 3D 장면을 만듭니다. Python이 한 판의 동작과 카메라를 제어하고 C++ 렌더러가 화면을 그립니다. 세 편의 한국어 음성을 포함하므로 기존 영상을 다시 만들 때 게임 클라이언트, 음성 API 키와 새 결제가 필요 없습니다.

## 처음 실행하기

64비트 Linux 또는 WSL2에서 아래 명령을 실행합니다. 이미 이 브랜치를 내려받았다면 `video-production/` 폴더로 이동해 설치 단계부터 진행하세요.

```bash
git clone --branch video-production --single-branch https://github.com/Daybreak365/countdown.git countdown-video
cd countdown-video/video-production
sudo apt-get install g++ ffmpeg fonts-noto-cjk python3-venv
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
bash build.sh --check
```

제작 환경은 Python 3.12, NumPy 2.3.5, Pillow 13.0.0, SciPy 1.17.0입니다. FFmpeg에는 libx264와 AAC 인코더가 필요합니다. 한글에는 `/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc`를 씁니다. 폰트나 인코더 버전이 달라지면 글자 모양이나 압축 결과가 달라질 수 있습니다.

`--check`는 브랜치에 포함된 모드 리소스 25개를 연결하고 렌더러를 컴파일합니다. 이어 세 편의 음원을 합성해 길이를 검사하고, `preview/`에 게임별로 대표 장면 5장씩, `web/`에 표지 3장을 만듭니다.

## 영상 출력

이 폴더에서 아래 명령을 실행하면 세 편을 모두 만들 수 있습니다. 한 편만 만들려면 두 명령에 같은 게임 키를 붙입니다.

```bash
bash build.sh
python web.py
```

```bash
bash build.sh pinball
python web.py pinball
```

| 키 | 한 판에서 보여 주는 내용 | 길이 | 24fps 프레임 수 |
| --- | --- | --- | --- |
| `crash` | 같은 불꽃에 100칩씩 걸고 각자 다른 시점에 내리기 | 78초 | 1,872 |
| `pinball` | 손잡이를 당겨 두 번째 길로 발사한 후 1.50배로 정산 | 83초 | 1,992 |
| `seotda` | 1월을 공개하고 2월 두 장으로 이땡 확정, 눈사람과 대전 | 89초 | 2,136 |

`build.sh`는 장면을 2560×1440으로 그린 뒤 1280×720, 24fps로 줄입니다. 마스터는 `masters/<키>-master.mp4`에 저장합니다. `web.py`는 두 번에 걸쳐 영상을 압축하고 음량을 맞춰 H.264 영상, 44.1kHz AAC 음성이 담긴 MP4를 만듭니다.

사이트에 쓸 파일은 `web/<키>.mp4`, `web/<키>.webp`, `web/<키>-chapters.json`입니다. JSON의 `duration`은 전체 길이, `seek`는 네 개의 장면 버튼이 이동할 시각이며 단위는 초입니다. 다시 실행하면 같은 이름의 결과를 교체합니다. 로컬 제작 명령은 사이트에 자동 배포하지 않습니다.

## 새 게임을 같은 방식으로 추가하기

1. **모드와 규칙을 확인합니다.** 이 브랜치의 기준은 [ce933f2](https://github.com/Daybreak365/countdown/commit/ce933f22bde4b6fbc2045b644bb6d7502f830768)입니다. 새 게임은 대상 모드의 테이블, 렌더러, 상호작용 판정과 점수 계산 코드를 확인하세요. 텍스처와 효과음을 `prepare.py`의 `FILES`에 등록합니다.
2. **플레이어 시점으로 한 판을 구성합니다.** [핀볼 장면](replay/pinball.py)의 `scene(t, T)`를 참고해 `replay/<키>.py`를 만듭니다. `meshes`는 장면 모델, `eye`는 눈 위치, `target`은 조준점이 닿는 위치, `fov`는 수직 시야각입니다. `title`, `action`, `scores`, `slot`, `hint`, `click`으로 화면 정보를 전달합니다. 클릭 시각부터 흐른 초를 `click`에 넣어 실제 버튼과 조준점을 맞춥니다. 공통 화면은 [movie.py](replay/movie.py)의 `make`와 `hud`, 실내는 [lounge.py](replay/lounge.py), 입체 모델과 투영은 [engine.py](replay/engine.py)와 [paint.cpp](replay/paint.cpp)에서 관리합니다.
3. **설명과 동작을 맞춥니다.** [seq.py](seq.py)의 `labels`, `subs`, `chap`에 이름, 줄 단위 자막, 챕터 이름을 등록합니다. [out/meta.json](out/meta.json)의 `starts`에는 자막 줄별 시작 시각과 마지막 종료 시각을 초 단위로 넣습니다. 첫 값은 0이며 전체 값은 자막보다 하나 많습니다.
4. **음성과 효과음을 연결합니다.** [speech.json](replay/speech.json)은 내레이션 원고입니다. 원고 수정만으로 음성 파일이 바뀌지는 않습니다. 기존 목소리는 ElevenLabs의 Kang입니다. 새 녹음은 `vox/<키>.wav`에 모노 44,100Hz, 16비트 PCM으로 저장합니다. [cuts.json](vox/cuts.json)에 문장별 시작 샘플을 0부터 적고 끝에 전체 샘플 수를 붙입니다. 초에 44,100을 곱해 정수로 반올림하세요. 크래시는 전체 녹음을 한 번에 재생하는 별도 경로를 씁니다. [mixaudio.py](replay/mixaudio.py)의 `assemble`과 `mix`에서 간격, 박자와 효과음 시점을 확인합니다.
5. **대표 장면과 이동 시각을 지정합니다.** [encode.py](replay/encode.py)의 `thumb`는 원래 장면 시간표 기준입니다. [check.py](check.py)의 검사 시각은 내레이션을 반영한 최종 영상 기준입니다. [web.py](web.py)의 `ANALYSIS`와 `RATE`에 비트레이트를, `CHAPTERS`에는 `starts`를 기준으로 0부터 세는 자막 번호 네 개를 등록합니다. `replay/meta.json`은 최종 시간표로 매번 자동 생성됩니다.
6. **화면과 음향을 확인합니다.** `bash build.sh --check`로 조준점, 조작 버튼, 칩과 점수, 자막 겹침을 확인하세요. `python replay/movie.py sheet pinball`은 자막마다 한 장면을, `python replay/movie.py sample pinball 37.73`은 원래 장면 시간표의 해당 시각을 보여 줍니다. 새 키를 쓰는 경우 명령의 `pinball`을 교체하세요.

## 모드 버전이 바뀌었을 때

`build.sh`는 기본으로 상위 폴더의 `mod/src/main/resources/assets/newyearcountdown/`을 읽습니다. 다른 모드 버전을 쓰려면 별도 체크아웃 경로를 지정합니다.

```bash
COUNTDOWN_ROOT=/path/to/countdown bash build.sh --check
```

`prepare.py`는 원본을 읽기만 하며 `resources.sha256.json`과 다른 파일을 알려 줍니다. 연결한 절대 경로는 로컬 전용 `assets.local.json`에 기록됩니다. 새 모드에 맞춰 형상과 물리를 변경했다면 아래 추출 데이터도 검토해야 합니다.

- 크래시 기계와 불꽃 궤적은 `replay/crash/parts.txt`, `replay/crash/rocket.txt`에 있습니다.
- 핀볼의 기계와 벽은 `replay/pinball/parts.json`, 80Hz 궤적과 충돌 39건은 `res/pinrun.json`에 있습니다. 기록을 만든 입력은 `PinballSim.run(3064L, 13/24f, 1)`입니다.
- 섯다의 탁자와 화투 배치는 `replay/seotda.py`에 있습니다.

영상 제작 코드는 `video-production` 브랜치에서 관리합니다. 사이트 배포 시에는 `gh-pages`의 `assets/rules/`에 MP4와 WebP를 반영하고, `server.html`의 파일 버전과 길이, 장면 버튼 시각을 함께 갱신합니다.
