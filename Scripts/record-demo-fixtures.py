#!/usr/bin/env python3
"""Records the demo data used by screen previews and snapshot tests.

Pulls a small, fixed set of real movies from the running Movies backend (which proxies TMDB):
6 now-playing movies, 4 upcoming movies and the full details (with trailer) of the first now-playing one, plus
their posters at a small size. Output goes to Mobile/iosApp/MoviesTests/Fixtures/.

Usage: python3 Scripts/record-demo-fixtures.py [--backend http://localhost:8080]

Upcoming release dates are moved five years ahead so they stay in the future: snapshots then keep showing
"Coming <date>" instead of changing once the real date passes. Re-record only on purpose, then re-record snapshots.

Movie data and images come from TMDB (https://www.themoviedb.org) and belong to their owners.
"""

import argparse
import json
import pathlib
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "Mobile/iosApp/MoviesTests/Fixtures"
POSTER_SIZE = "w342"


def get_json(url: str):
    with urllib.request.urlopen(url, timeout=20) as response:
        return json.load(response)


def download(url: str, target: pathlib.Path) -> None:
    with urllib.request.urlopen(url, timeout=20) as response:
        target.write_bytes(response.read())


def summary(movie: dict, shift_years: int = 0) -> dict:
    release = movie.get("releaseDate")
    if release and shift_years:
        year, rest = release.split("-", 1)
        release = f"{int(year) + shift_years}-{rest}"
    return {
        "id": movie["id"],
        "title": movie["title"],
        "overview": movie.get("overview", ""),
        "releaseDate": release,
        "voteAverage": movie.get("voteAverage", 0.0),
        "voteCount": movie.get("voteCount", 0),
        "posterUrl": f"fixture://poster/{movie['id']}" if movie.get("posterUrl") else None,
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--backend", default="http://localhost:8080")
    api = parser.parse_args().backend.rstrip("/") + "/api/v1"

    now_playing = get_json(f"{api}/movies?category=now_playing&page=1")["results"]
    now_playing = [m for m in now_playing if m.get("posterUrl")][:6]
    upcoming = get_json(f"{api}/movies?category=upcoming&page=1")["results"]
    upcoming = [m for m in upcoming if m.get("posterUrl")][:4]
    details = get_json(f"{api}/movies/{now_playing[0]['id']}")

    OUTPUT.mkdir(parents=True, exist_ok=True)
    for old in OUTPUT.glob("poster-*.jpg"):
        old.unlink()
    for movie in now_playing + upcoming:
        poster = movie["posterUrl"].replace("/w500/", f"/{POSTER_SIZE}/")
        download(poster, OUTPUT / f"poster-{movie['id']}.jpg")

    trailer = details.get("trailer")
    fixtures = {
        "source": "TMDB via the Movies backend; upcoming dates shifted +5 years",
        "nowPlaying": [summary(m) for m in now_playing],
        "upcoming": [summary(m, shift_years=5) for m in upcoming],
        "details": {
            **summary(details),
            "runtime": details.get("runtime"),
            "genres": details.get("genres", []),
            "tagline": details.get("tagline"),
            "trailer": {"name": trailer["name"], "key": trailer["key"]} if trailer else None,
        },
    }
    (OUTPUT / "demo-movies.json").write_text(json.dumps(fixtures, indent=2, ensure_ascii=False) + "\n")
    print(f"Recorded {len(now_playing)} now-playing, {len(upcoming)} upcoming movies into {OUTPUT}")


if __name__ == "__main__":
    main()
