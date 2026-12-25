#!/usr/bin/env bash
# Prepare InkTalk's pinned, permissively licensed librime build inputs.
# This file is released under the project MIT license.

set -Eeuo pipefail

LIBRIME_REPOSITORY="https://github.com/rime/librime.git"
LIBRIME_COMMIT="33e78140250125871856cdc5b42ddc6a5fcd3cd4"
BOOST_VERSION="1.89.0"
BOOST_ARCHIVE="boost-${BOOST_VERSION}-cmake.tar.xz"
BOOST_URL="https://github.com/boostorg/boost/releases/download/boost-${BOOST_VERSION}/${BOOST_ARCHIVE}"
BOOST_SHA256="67acec02d0d118b5de9eb441f5fb707b3a1cdd884be00ca24b9a73c995511f74"

LEVELDB_COMMIT="99b3c03b3284f5886f9ef9a4ef703d57373e61be"
MARISA_COMMIT="3e87d53b78e15f2f43783d5e376561a8c9722051"
OPENCC_COMMIT="556ed22496d650bd0b13b6c163be9814637970ae"
YAML_CPP_COMMIT="2f86d13775d119edbb69af52e5f566fd65c6953b"

script_directory="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
repository_root="$(cd "${script_directory}/.." && pwd -P)"
vendor_directory="${INKTALK_LIBRIME_VENDOR_DIR:-${repository_root}/app/src/main/cpp/vendor}"
mkdir -p "${vendor_directory}"
vendor_directory="$(cd "${vendor_directory}" && pwd -P)"

if [[ "${INKTALK_LIBRIME_LOCK_HELD:-}" != "1" ]]; then
  if ! command -v python3 >/dev/null 2>&1; then
    printf 'Missing required command: python3\n' >&2
    exit 1
  fi
  exec python3 "${script_directory}/run_with_advisory_lock.py" \
    "${vendor_directory}/.prepare-librime.lockfile" \
    bash "${BASH_SOURCE[0]}" "$@"
fi
temporary_directory=""
cleanup() {
  case "${temporary_directory:-}" in
    "${vendor_directory}"/.prepare-librime.*)
      rm -rf -- "${temporary_directory}"
      ;;
  esac
}
trap cleanup EXIT

for command_name in git curl tar awk; do
  if ! command -v "${command_name}" >/dev/null 2>&1; then
    printf 'Missing required command: %s\n' "${command_name}" >&2
    exit 1
  fi
done

sha256_file() {
  local file_path="$1"
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "${file_path}" | awk '{print $1}'
  elif command -v sha256sum >/dev/null 2>&1; then
    sha256sum "${file_path}" | awk '{print $1}'
  else
    printf 'Neither shasum nor sha256sum is available\n' >&2
    return 1
  fi
}

temporary_directory="$(mktemp -d "${vendor_directory}/.prepare-librime.XXXXXX")"

verify_clean_git_checkout() {
  local checkout="$1"
  local expected_commit="$2"
  local description="$3"
  if [[ ! -d "${checkout}/.git" && ! -f "${checkout}/.git" ]]; then
    printf '%s is not a Git checkout: %s\n' "${description}" "${checkout}" >&2
    return 1
  fi
  local actual_commit
  actual_commit="$(git -C "${checkout}" rev-parse HEAD)"
  if [[ "${actual_commit}" != "${expected_commit}" ]]; then
    printf '%s pin mismatch: expected %s, found %s\n' \
      "${description}" "${expected_commit}" "${actual_commit}" >&2
    return 1
  fi
  local changes
  changes="$(git -C "${checkout}" status --porcelain --untracked-files=all | \
    awk '$0 != "?? .inktalk-source-pin" { print }')"
  if [[ -n "${changes}" ]]; then
    printf '%s checkout has local changes; refusing to overwrite it:\n%s\n' \
      "${description}" "${changes}" >&2
    return 1
  fi
}

verify_submodule() {
  local librime_checkout="$1"
  local relative_path="$2"
  local expected_commit="$3"
  verify_clean_git_checkout \
    "${librime_checkout}/${relative_path}" \
    "${expected_commit}" \
    "librime submodule ${relative_path}"
}

prepare_librime() {
  local destination="${vendor_directory}/librime"
  local marker="${destination}/.inktalk-source-pin"
  local expected_marker="librime ${LIBRIME_COMMIT}"

  if [[ ! -e "${destination}" ]]; then
    local candidate="${temporary_directory}/librime"
    git clone --filter=blob:none --no-checkout \
      "${LIBRIME_REPOSITORY}" "${candidate}"
    git -C "${candidate}" checkout --detach "${LIBRIME_COMMIT}"
    git -C "${candidate}" submodule update --init \
      deps/leveldb deps/marisa-trie deps/opencc deps/yaml-cpp
    printf '%s\n' "${expected_marker}" > "${candidate}/.inktalk-source-pin"
    mv "${candidate}" "${destination}"
  fi

  if [[ ! -f "${marker}" || "$(tr -d '\r\n' < "${marker}")" != "${expected_marker}" ]]; then
    printf 'Missing or invalid librime pin marker: %s\n' "${marker}" >&2
    return 1
  fi
  verify_clean_git_checkout "${destination}" "${LIBRIME_COMMIT}" "librime"
  verify_submodule "${destination}" deps/leveldb "${LEVELDB_COMMIT}"
  verify_submodule "${destination}" deps/marisa-trie "${MARISA_COMMIT}"
  verify_submodule "${destination}" deps/opencc "${OPENCC_COMMIT}"
  verify_submodule "${destination}" deps/yaml-cpp "${YAML_CPP_COMMIT}"
}

prepare_boost() {
  local destination="${vendor_directory}/boost-${BOOST_VERSION}"
  local expected_marker="boost ${BOOST_VERSION} sha256 ${BOOST_SHA256}"
  local marker="${destination}/.inktalk-source-pin"

  if [[ ! -e "${destination}" ]]; then
    local archive="${temporary_directory}/${BOOST_ARCHIVE}"
    curl --proto '=https' --tlsv1.2 --fail --location --retry 3 \
      --output "${archive}" "${BOOST_URL}"
    local actual_sha256
    actual_sha256="$(sha256_file "${archive}")"
    if [[ "${actual_sha256}" != "${BOOST_SHA256}" ]]; then
      printf 'Boost archive checksum mismatch: expected %s, found %s\n' \
        "${BOOST_SHA256}" "${actual_sha256}" >&2
      return 1
    fi
    tar -xf "${archive}" -C "${temporary_directory}"
    local candidate="${temporary_directory}/boost-${BOOST_VERSION}"
    if [[ ! -f "${candidate}/CMakeLists.txt" || ! -f "${candidate}/LICENSE_1_0.txt" ]]; then
      printf 'Boost archive did not contain the expected source tree\n' >&2
      return 1
    fi
    printf '%s\n' "${expected_marker}" > "${candidate}/.inktalk-source-pin"
    mv "${candidate}" "${destination}"
  fi

  if [[ ! -f "${marker}" || "$(tr -d '\r\n' < "${marker}")" != "${expected_marker}" ]]; then
    printf 'Missing or invalid Boost pin marker: %s\n' "${marker}" >&2
    return 1
  fi
  if [[ ! -f "${destination}/CMakeLists.txt" || ! -f "${destination}/LICENSE_1_0.txt" ]]; then
    printf 'Boost source tree is incomplete: %s\n' "${destination}" >&2
    return 1
  fi

  # Keep an index-only Git tree for the extracted archive. Subsequent builds
  # detect modified, deleted, or added source files without redownloading it.
  if [[ ! -d "${destination}/.git" ]]; then
    git -C "${destination}" init --quiet
    printf '.inktalk-source-*\n' >> "${destination}/.git/info/exclude"
    git -C "${destination}" add --all
    git -C "${destination}" write-tree > "${destination}/.inktalk-source-tree"
  fi
  if ! git -C "${destination}" rev-parse --verify HEAD >/dev/null 2>&1; then
    git -C "${destination}" \
      -c user.name="InkTalk source verifier" \
      -c user.email="source-verifier@invalid" \
      -c commit.gpgsign=false \
      commit --quiet --no-gpg-sign -m "Record verified Boost ${BOOST_VERSION} source tree"
  fi
  if [[ ! -f "${destination}/.inktalk-source-tree" ]]; then
    printf 'Boost source tree marker is missing: %s\n' "${destination}" >&2
    return 1
  fi
  local boost_changes
  boost_changes="$(git -C "${destination}" status --porcelain --untracked-files=all | \
    awk '$0 !~ /[?][?] \.inktalk-source-/ { print }')"
  if [[ -n "${boost_changes}" ]]; then
    printf 'Boost source tree has local changes; refusing to build it:\n%s\n' \
      "${boost_changes}" >&2
    return 1
  fi
  local expected_tree actual_tree
  expected_tree="$(tr -d '\r\n' < "${destination}/.inktalk-source-tree")"
  actual_tree="$(git -C "${destination}" write-tree)"
  if [[ "${actual_tree}" != "${expected_tree}" ]]; then
    printf 'Boost source tree hash mismatch: expected %s, found %s\n' \
      "${expected_tree}" "${actual_tree}" >&2
    return 1
  fi
}

prepare_librime
prepare_boost

printf 'Prepared librime %s and Boost %s in %s\n' \
  "${LIBRIME_COMMIT}" "${BOOST_VERSION}" "${vendor_directory}"
