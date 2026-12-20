/** @type {import('next').NextConfig} */
const nextConfig = {
  reactStrictMode: true,
  output: "standalone",
  agentRules: false,
  experimental: {
    agentUpgrade: false,
  },
};

export default nextConfig;
