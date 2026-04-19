/** @type {import('next').NextConfig} */
const nextConfig = {
    // Allows ngrok tunnels to work with Next.js HMR (Hot Module Replacement)
    devIndicators: {
        appIsrStatus: false,
    },
    experimental: {
        allowedDevOrigins: [
            'localhost:3000',
            'localhost:3001',
            '*.ngrok-free.app' // Trust all ngrok tunnels
        ]
    }
};

module.exports = nextConfig;
