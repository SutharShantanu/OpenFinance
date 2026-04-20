/** @type {import('next').NextConfig} */
const nextConfig = {
    // Allows ngrok tunnels to work with Next.js HMR
    devIndicators: {
        appIsrStatus: false,
    },
    // For Next.js 15+, this key is often used for CORS in development
    experimental: {
        serverActions: {
            allowedOrigins: [
                '8121-122-162-148-91.ngrok-free.app',
                'localhost:3000'
            ]
        }
    }
};

module.exports = nextConfig;
