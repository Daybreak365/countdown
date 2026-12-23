# 카운트다운 겨울 카지노 영상 제작

`video-production` 브랜치에는 불꽃 크래시, 핀볼, 섯다 영상에 쓴 1인칭 3D 렌더러와 모드 리소스, 내레이션이 함께 들어 있습니다. [제작 안내서](video-production/README.md)에 설치 방법과 새 게임을 추가할 때 수정할 파일을 정리했습니다.

작업을 시작할 때는 이 브랜치의 [제작 폴더](video-production/)를 사용하세요. 의존성이 준비된 Linux 환경에서는 저장소 루트에서 다음 명령으로 세 편의 대표 장면과 음향을 확인할 수 있습니다.

```bash
bash video-production/build.sh --check
```

## 다음 채팅에서 이어서 작업하기

> Daybreak365/countdown의 video-production 브랜치에서 video-production/README.md를 읽고, 불꽃 크래시·핀볼·섯다와 같은 1인칭 3D 방식으로 [게임 이름] 설명 영상을 만들어 줘. 최신 모드의 규칙과 조작 위치를 확인하고 기존 카메라, 조준점, 핫바, 자막과 음향 방식을 유지해 줘. 먼저 대표 장면을 검증하고 사이트용 MP4, WebP와 장면 이동 시각을 만들어 줘.

| 게임 | 제작 코드 | 사이트에서 보기 |
| --- | --- | --- |
| 불꽃 크래시 | [crash.py](video-production/replay/crash.py) | [1분 18초](https://countdown.daybreak.kr/server.html#casino-crash) |
| 핀볼 | [pinball.py](video-production/replay/pinball.py) | [1분 23초](https://countdown.daybreak.kr/server.html#casino-pinball) |
| 섯다 | [seotda.py](video-production/replay/seotda.py) | [1분 29초](https://countdown.daybreak.kr/server.html#casino-seotda) |

원본 영상의 기준은 [모드 ce933f2](https://github.com/Daybreak365/countdown/commit/ce933f22bde4b6fbc2045b644bb6d7502f830768)와 [사이트 a905d03](https://github.com/Daybreak365/countdown/commit/a905d0301d7d3a37f1b492caf152af68694456d7)입니다. 영상 제작 코드는 이 브랜치에서 관리하고 게임 개발은 `main`, 사이트 배포는 `gh-pages`에서 진행합니다.
