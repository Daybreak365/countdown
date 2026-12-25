# 소원 AI 비용 분석 도구

모두 읽기 전용이고 API를 부르지 않는다. 결과에는 소원 내용·이름·UUID가 나오지 않는다(P1, W01 같은 번호). Python 3.11 이상과 `numpy`가 필요하다.

```
cd mod/tools/wishcost
python check.py                                  # 로그 합계와 usage.json 합계가 맞는지
python analyze.py --section stats                # 실측 통계, 상위 10개, 12-25 시험
python analyze.py --section sim                  # 캐시 방식 A~F 비교, 민감도
python analyze.py --section event --krw 1335.4   # 연말 몬테카를로 (--runs, --seed)
python usage_log.py [usage-log 폴더]              # 새 버전 배포 뒤 요청별 실측
```

| 파일 | 하는 일 |
|---|---|
| `collect.py` | `server/logs`, `mod/run/logs`에서 턴 기록 읽기 |
| `dataset.py` | 턴에 모델·지침 크기·익명 번호 붙이기. 추정에 쓴 상수(`S_TOOLS`, `FORCED`, `instructions_tokens`)가 여기 있다 |
| `model.py` | 요금표와 캐시 방식별 토큰 계산 |
| `analyze.py` | 표 출력 |
| `usage_log.py` | 새 버전이 남기는 `usage-log/*.jsonl` 요약. 예상과 실제 적중률 비교에 쓴다 |

- 요금이 바뀌면 `model.py`의 `PRICE`를 고친다.
- `analyze.py`는 2026-12-25까지의 기록에 맞춰져 있다. 그 뒤의 기록은 `usage_log.py`로 본다.
- 지금 프롬프트의 고정 부분은 `./gradlew test --tests '*PromptDumpTest'`가 `mod/build/wishcost/static-prompt.json`에 쓴다.
- 결과 보고서: `docs/WISH_AI_COST_ANALYSIS.md`
