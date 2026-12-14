from __future__ import annotations

import argparse
import json
from pathlib import Path

from marketmind.inference import MODEL_DIR
from marketmind.pipeline import DATA_DIR
from marketmind.prospective import (
    DEFAULT_LEDGER_PATH,
    DEFAULT_PROSPECTIVE_REPORT_PATH,
    run_prospective_cli,
)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Record frozen forward-only predictions and evaluate matured prospective observations."
    )
    parser.add_argument(
        "--record-current",
        action="store_true",
        help="Append the latest local session prediction to the frozen prospective ledger.",
    )
    parser.add_argument("--model-dir", type=Path, default=MODEL_DIR)
    parser.add_argument("--data-dir", type=Path, default=DATA_DIR)
    parser.add_argument("--ledger-path", type=Path, default=DEFAULT_LEDGER_PATH)
    parser.add_argument("--report-path", type=Path, default=DEFAULT_PROSPECTIVE_REPORT_PATH)
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    report = run_prospective_cli(
        model_dir=args.model_dir,
        data_dir=args.data_dir,
        ledger_path=args.ledger_path,
        report_path=args.report_path,
        record_current=args.record_current,
    )
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
