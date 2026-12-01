/// Creates a screen's ViewModel once, on first use, the way `@StateObject` does.
///
/// SwiftUI runs a view's `init` again on every parent update, and `@State(initialValue:)` evaluates its argument each
/// time, so a ViewModel created there would build (and throw away) a Kotlin store per update. A screen instead keeps
/// one of these in `@State` (creating it is free; SwiftUI keeps the first) and reads its ViewModel through it:
///
///     @State private var viewModelStorage = LazyViewModel<MovieListViewModel>()
///     private var viewModel: MovieListViewModel { viewModelStorage(makeViewModel) }
final class LazyViewModel<ViewModel: AnyObject> {
    private var viewModel: ViewModel?

    /// The ViewModel, created with `make` the first time it is asked for.
    func callAsFunction(_ make: () -> ViewModel) -> ViewModel {
        if let viewModel { return viewModel }
        let created = make()
        viewModel = created
        return created
    }
}
