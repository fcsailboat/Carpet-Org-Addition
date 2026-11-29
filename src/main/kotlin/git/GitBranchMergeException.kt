package git

class GitBranchMergeException : RuntimeException {
    constructor(
        current: String,
        other: String,
        solution: String
    ) : super("[current=$current, other=$other] - $solution")
}