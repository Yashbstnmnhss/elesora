import argparse
import csv
from collections import Counter
from pathlib import Path


def read_rows(path):
    with path.open(encoding="utf-8", newline="") as source:
        return list(csv.DictReader(source, delimiter="\t"))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("dump", type=Path)
    parser.add_argument("review", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--overwrite", action="store_true")
    args = parser.parse_args()

    if args.output.exists() and not args.overwrite:
        raise FileExistsError(f"refusing to overwrite existing review: {args.output}")

    dump = read_rows(args.dump)
    review = read_rows(args.review)
    reviews = {row["id"]: row for row in review}
    if len(reviews) != len(review):
        raise ValueError("duplicate id in review")
    items = [row for row in dump if row["id"].startswith("minecraft:")]
    if len({row["id"] for row in items}) != len(items):
        raise ValueError("duplicate minecraft id in dump")

    fields = ["id", "review_status", "audit_verdict", "audit_reason", "tab", "primitive",
              "formula", "mass", "phase", "root", "edge", "parts", "flags", "form"]
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8", newline="") as target:
        writer = csv.DictWriter(target, fieldnames=fields, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        for item in sorted(items, key=lambda row: row["id"]):
            audit = reviews.get(item["id"], {})
            writer.writerow({
                "id": item["id"],
                "review_status": "pending",
                "audit_verdict": audit.get("verdict", "not_in_audit"),
                "audit_reason": audit.get("reason", ""),
                **{key: item.get(key) or "" for key in fields[4:]},
            })
    print(f"minecraft items: {len(items)}")
    print(f"audit verdicts: {dict(sorted(Counter(reviews.get(item['id'], {}).get('verdict', 'not_in_audit') for item in items).items()))}")


if __name__ == "__main__":
    main()
