process.env.REACT_APP_ADMIN_ONLY = "true";
process.env.REACT_APP_API_URL = process.env.REACT_APP_API_URL || "https://oldb.tr";
process.env.GENERATE_SOURCEMAP = "false";
process.env.INLINE_RUNTIME_CHUNK = "false";
process.env.BUILD_PATH = "build-admin";
require("react-scripts/scripts/build");
