import { NextResponse } from 'next/server';

export async function GET() {
  const accessKey = process.env.UNSPLASH_ACCESS_KEY;

  // Fallback images in case API key is missing or limit is reached
  const fallbacks = [
    "https://images.unsplash.com/photo-1554224155-6726b3ff858f?q=80&w=2000&auto=format&fit=crop",
    "https://images.unsplash.com/photo-1460925895917-afdab827c52f?q=80&w=2000&auto=format&fit=crop",
    "https://images.unsplash.com/photo-1551288049-bebda4e38f71?q=80&w=2000&auto=format&fit=crop",
    "https://images.unsplash.com/photo-1557683316-973673baf926?q=80&w=2000&auto=format&fit=crop"
  ];

  if (!accessKey) {
    const randomFallback = fallbacks[Math.floor(Math.random() * fallbacks.length)];
    return NextResponse.json({ url: randomFallback });
  }

  try {
    const response = await fetch(
      `https://api.unsplash.com/photos/random?query=finance,abstract,dark,luxury&orientation=landscape&content_filter=high`, 
      {
        headers: {
          Authorization: `Client-ID ${accessKey}`
        },
        next: { revalidate: 3600 } // Cache for 1 hour to avoid hitting limits
      }
    );

    if (!response.ok) throw new Error('Unsplash API error');

    const data = await response.json();
    return NextResponse.json({ 
      url: data.urls.regular,
      photographer: data.user.name,
      link: data.links.html
    });
  } catch (error) {
    const randomFallback = fallbacks[Math.floor(Math.random() * fallbacks.length)];
    return NextResponse.json({ url: randomFallback });
  }
}
