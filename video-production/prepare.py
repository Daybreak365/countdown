"""로컬 모드의 리소스를 읽기 전용으로 연결한다. 폴더를 옮겼다면 다시 실행한다."""
import argparse
import json
import hashlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent
REVISION = "ce933f22bde4b6fbc2045b644bb6d7502f830768"
RESOURCES = Path("mod/src/main/resources/assets/newyearcountdown")
FILES = {
    "textures": [f"jjan_{m}.png" for m in ("white", "plank", "fabric", "wood", "metal")]
                + ["pinball_field.png", "seotda_felt.png", "hwatu.png"]
                + [f"chip_{m}.png" for m in ("wood", "iron", "gold", "diamond", "netherite")],
    "lang": ["ko_kr.json"],
    "sounds": [f"{name}.ogg" for name in (
        "card_deal_1", "card_flip_1", "card_shuffle", "casino_chip", "crash_rise",
        "pinball_bonus", "pinball_bumper", "pinball_drain", "pinball_flip",
        "pinball_lane", "pinball_launch")],
}


def prepare(checkout):
    checkout = checkout.resolve()
    base = checkout / RESOURCES
    if not base.is_dir():
        raise SystemExit(f"모드 저장소의 루트 경로를 지정하세요. 찾지 못한 경로는 {base}입니다.")
    baseline = json.loads((ROOT / "resources.sha256.json").read_text(encoding="utf-8"))
    changed = []
    links = {}
    for category, names in FILES.items():
        directory = base / category
        for name in names:
            sources = sorted(directory.rglob(name))
            if len(sources) != 1:
                raise SystemExit(f"{directory} 아래 {name} 파일을 하나만 찾아야 합니다. 검색 결과 {sources}")
            links[name] = str(sources[0])
            if hashlib.sha256(sources[0].read_bytes()).hexdigest() != baseline.get(name):
                changed.append(name)
    if changed:
        print(f"제작 기준 {REVISION[:7]}과 다른 리소스가 있습니다. " + ", ".join(changed))
    (ROOT / "assets.local.json").write_text(json.dumps(links, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"리소스 {len(links)}개를 연결했습니다.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("checkout", type=Path, nargs="?", default=ROOT.parent, help="mod 폴더가 있는 저장소 루트")
    prepare(parser.parse_args().checkout)
