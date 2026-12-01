import Foundation
import Shared
import UIKit

/// The recorded demo movies (`Fixtures/demo-movies.json`, written by `Scripts/record-demo-fixtures.py`) turned into
/// shared `PreviewFixtures`, with their posters served from the test bundle for `fixture://poster/<id>` URLs.
enum DemoFixtures {
    private final class BundleToken {}

    private static let bundle = Bundle(for: BundleToken.self)

    static let preview: PreviewFixtures = {
        guard let url = bundle.url(forResource: "demo-movies", withExtension: "json") else {
            preconditionFailure("demo-movies.json is missing from the test bundle")
        }
        do {
            let file = try JSONDecoder().decode(FixtureFile.self, from: Data(contentsOf: url))
            return PreviewFixtures(
                nowPlaying: file.nowPlaying.map(\.movie),
                upcoming: file.upcoming.map(\.movie),
                details: file.details.movieDetails
            )
        } catch {
            preconditionFailure("demo-movies.json can't be decoded: \(error)")
        }
    }()

    /// The recorded poster for a `fixture://poster/<id>` URL.
    static func poster(for url: String) -> UIImage? {
        guard url.hasPrefix("fixture://poster/"), let id = url.split(separator: "/").last else { return nil }
        guard let file = bundle.url(forResource: "poster-\(id)", withExtension: "jpg") else { return nil }
        return UIImage(contentsOfFile: file.path)
    }
}

private struct FixtureFile: Decodable {
    let nowPlaying: [FixtureMovie]
    let upcoming: [FixtureMovie]
    let details: FixtureDetails
}

private struct FixtureMovie: Decodable {
    let id: Int32
    let title: String
    let overview: String
    let releaseDate: String?
    let voteAverage: Double
    let voteCount: Int32
    let posterUrl: String?

    var movie: Movie {
        Movie(
            id: id,
            title: title,
            overview: overview,
            releaseDate: ReleaseDate.companion.parse(value: releaseDate),
            voteAverage: voteAverage,
            voteCount: voteCount,
            posterUrl: posterUrl,
            backdropUrl: nil
        )
    }
}

private struct FixtureDetails: Decodable {
    struct FixtureTrailer: Decodable {
        let name: String
        let key: String
    }

    let id: Int32
    let title: String
    let overview: String
    let releaseDate: String?
    let voteAverage: Double
    let voteCount: Int32
    let posterUrl: String?
    let runtime: Int32?
    let genres: [String]
    let tagline: String?
    let trailer: FixtureTrailer?

    var movieDetails: MovieDetails {
        let movie = FixtureMovie(
            id: id,
            title: title,
            overview: overview,
            releaseDate: releaseDate,
            voteAverage: voteAverage,
            voteCount: voteCount,
            posterUrl: posterUrl
        ).movie
        return MovieDetails(
            movie: movie,
            runtimeMinutes: runtime.map { KotlinInt(int: $0) },
            genres: genres,
            tagline: tagline,
            trailer: trailer.flatMap { Trailer.companion.of(name: $0.name, key: $0.key) }
        )
    }
}
