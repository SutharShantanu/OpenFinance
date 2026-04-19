"use client";

import Link from "next/link";
import { Separator } from "@/components/ui/separator";
import {
    HoverCard,
    HoverCardContent,
    HoverCardTrigger,
} from "@/components/ui/hover-card";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { CalendarDays, Heart } from "lucide-react";
import { RiLinkedinBoxFill, RiGithubFill } from "@remixicon/react";

export default function Footer() {
    return (
        <footer className="w-[95%] max-w-7xl mx-auto border border-b-0 rounded-t-xl px-4 flex items-center justify-between min-h-15 mt-20 backdrop-blur-sm">
            <div className="text-muted-foreground text-xs flex gap-2 items-center">
                <HoverCard>
                    <HoverCardTrigger asChild>
                        <div className="flex items-center gap-1.5 cursor-help hover:text-foreground transition-colors py-1">
                            Built by <span className="font-bold text-primary">Shantanu</span> with <Heart className="h-3 w-3 text-red-500 fill-red-500" />
                        </div>
                    </HoverCardTrigger>
                    <HoverCardContent className="w-80">
                        <div className="flex justify-between space-x-4">
                            <Avatar>
                                <AvatarImage src="https://github.com/SutharShantanu.png" />
                                <AvatarFallback>SS</AvatarFallback>
                            </Avatar>
                            <div className="space-y-1">
                                <h4 className="text-sm font-semibold">@SutharShantanu</h4>
                                <p className="text-sm">
                                    Crafting beautiful & functional digital experiences. Open source enthusiast.
                                </p>
                                <div className="flex items-center pt-2">
                                    <CalendarDays className="mr-2 h-4 w-4 opacity-70" />{" "}
                                    <span className="text-xs text-muted-foreground">
                                        Joined GitHub 2021
                                    </span>
                                </div>
                            </div>
                        </div>
                    </HoverCardContent>
                </HoverCard>
            </div>
            <div className="flex gap-2 items-center">
                <Link
                    href="https://www.linkedin.com/in/shantanu-suthar"
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center"
                    aria-label="LinkedIn"
                >
                    <RiLinkedinBoxFill className="h-6 w-6 text-muted-foreground hover:text-[#0a66c2] transition-colors" />
                </Link>
                <Separator orientation="vertical" className="h-7 mx-1" />
                <Link
                    href="https://github.com/SutharShantanu"
                    target="_blank"
                    rel="noreferrer"
                    className="flex items-center"
                    aria-label="GitHub"
                >
                    <RiGithubFill className="h-6 w-6 text-muted-foreground hover:text-foreground transition-colors" />
                </Link>
            </div>
        </footer>
    );
}
