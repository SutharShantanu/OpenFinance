import * as React from "react";
import {
  format,
  eachYearOfInterval,
  startOfYear,
  endOfYear,
  eachMonthOfInterval,
  isBefore,
  isAfter,
} from "date-fns";
import { CalendarIcon, ChevronDown, ChevronLeft, ChevronRight } from "lucide-react";
import { MonthCaptionProps, MonthGridProps, useNavigation } from "react-day-picker";

import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Calendar } from "@/components/ui/calendar";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import { ScrollArea } from "@/components/ui/scroll-area";
import { Badge } from "@/components/ui/badge";

export interface DatePickerProps {
  date?: Date;
  setDate: (date?: Date) => void;
  placeholder?: string;
  className?: string;
  startYear?: number;
  endYear?: number;
  disabled?: boolean;
}

export function DatePicker({
  date,
  setDate,
  placeholder = format(new Date(), "LLL dd, y"),
  className,
  startYear = new Date().getFullYear() - 10,
  endYear = new Date().getFullYear() + 10,
  disabled,
}: DatePickerProps) {
  const [month, setMonth] = React.useState(date || new Date());
  const [isYearView, setIsYearView] = React.useState(false);
  const [selectedYear, setSelectedYear] = React.useState<number | null>(null);
  const [isOpen, setIsOpen] = React.useState(false);

  const startDate = startOfYear(new Date(startYear, 0));
  const endDate = endOfYear(new Date(endYear, 11));

  const years = eachYearOfInterval({
    end: endOfYear(endDate),
    start: startOfYear(startDate),
  });

  // Update calendar month when date changes externally
  React.useEffect(() => {
    if (date) {
      setMonth(date);
    }
  }, [date]);

  return (
    <Popover open={disabled ? false : isOpen} onOpenChange={disabled ? undefined : setIsOpen}>
      <PopoverTrigger asChild>
        <Button
          variant={"outline"}
          disabled={disabled}
          className={cn(
            "bg-input/50 w-full justify-between text-left font-normal disabled:cursor-not-allowed disabled:opacity-70",
            !date && "text-muted-foreground",
            className,
          )}
        >
          <span className="truncate">{date ? format(date, "LLL dd, y") : placeholder}</span>
          <CalendarIcon className="text-muted-foreground size-4 shrink-0" />
        </Button>
      </PopoverTrigger>
      <PopoverContent align="start" className="w-fit">
        <Calendar
          mode="single"
          selected={date}
          onSelect={(d) => {
            setDate(d);
            if (d) setIsOpen(false);
          }}
          month={month}
          onMonthChange={setMonth}
          defaultMonth={date || new Date()}
          startMonth={startDate}
          endMonth={endDate}
          classNames={{
            month_caption: "flex items-center justify-between",
          }}
          components={{
            Nav: () => <></>,
            MonthCaption: (props: MonthCaptionProps) => {
              const { goToMonth, previousMonth, nextMonth } = useNavigation();
              return (
                <div className="mb-4 flex w-full items-center justify-between gap-2">
                  <CaptionLabel
                    isYearView={isYearView}
                    setIsYearView={(val) => {
                      setIsYearView(val);
                      if (!val) setSelectedYear(null);
                    }}
                    displayMonth={props.calendarMonth.date}
                  />
                  <div className="flex items-center gap-1">
                    <Button
                      variant="ghost"
                      size="icon"
                      className="hover:bg-muted flex h-8 w-8 shrink-0 items-center justify-center rounded-lg transition-colors disabled:opacity-30"
                      disabled={!previousMonth}
                      onClick={() => previousMonth && goToMonth(previousMonth)}
                    >
                      <ChevronLeft className="h-4 w-4" />
                    </Button>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="hover:bg-muted flex h-8 w-8 shrink-0 items-center justify-center rounded-lg transition-colors disabled:opacity-30"
                      disabled={!nextMonth}
                      onClick={() => nextMonth && goToMonth(nextMonth)}
                    >
                      <ChevronRight className="h-4 w-4" />
                    </Button>
                  </div>
                </div>
              );
            },
            MonthGrid: (props: MonthGridProps) => (
              <MonthGrid
                className={props.className}
                currentMonth={month.getMonth()}
                currentYear={month.getFullYear()}
                endDate={endDate}
                isYearView={isYearView}
                onMonthSelect={(selectedMonth: Date) => {
                  setMonth(selectedMonth);
                  setIsYearView(false);
                  setSelectedYear(null);
                }}
                startDate={startDate}
                years={years}
                selectedYear={selectedYear}
                setSelectedYear={setSelectedYear}
              >
                {props.children}
              </MonthGrid>
            ),
          }}
        />
        {date && <Badge variant="outline" className="mt-2 block w-fit mx-auto">{format(date, "LLL dd, y")}</Badge>}
      </PopoverContent>
    </Popover>
  );
}

function MonthGrid({
  className,
  children,
  isYearView,
  years,
  currentYear,
  currentMonth,
  onMonthSelect,
  selectedYear,
  setSelectedYear,
  startDate,
  endDate,
}: {
  className?: string;
  children: React.ReactNode;
  isYearView: boolean;
  startDate: Date;
  endDate: Date;
  years: Date[];
  currentYear: number;
  currentMonth: number;
  onMonthSelect: (date: Date) => void;
  selectedYear: number | null;
  setSelectedYear: React.Dispatch<React.SetStateAction<number | null>>;
}) {
  const scrollAreaRef = React.useRef<HTMLDivElement>(null);

  React.useEffect(() => {
    if (isYearView && scrollAreaRef.current) {
      const activeElement = scrollAreaRef.current.querySelector(
        "[data-active='true']",
      ) as HTMLElement | null;

      if (activeElement) {
        activeElement.scrollIntoView({ block: "center" });
      }
    }
  }, [isYearView, selectedYear]);

  return (
    <div className="relative">
      <table className={className}>{children}</table>
      {isYearView && (
        <div className="bg-background absolute inset-0 z-20">
          <div className="h-full" ref={scrollAreaRef}>
            <ScrollArea className="h-full">
              <div className="px-3 pt-1 pb-3">
                {selectedYear === null ? (
                  <div className="grid grid-cols-4 gap-2">
                    {years.map((year) => {
                      const y = year.getFullYear();
                      const isCurrent = y === currentYear;
                      return (
                        <Button
                          key={y}
                          variant={isCurrent ? "default" : "outline"}
                          size="sm"
                          className={`text-xs font-semibold ${isCurrent ? "" : "text-muted-foreground"}`}
                          data-active={isCurrent}
                          onClick={() => setSelectedYear(y)}
                        >
                          {y}
                        </Button>
                      );
                    })}
                  </div>
                ) : (
                  <div className="flex flex-col gap-2">
                    <div className="flex items-center gap-2">
                      <Button variant="ghost" size="sm" onClick={() => setSelectedYear(null)}>
                        <ChevronLeft className="size-4" />
                        {selectedYear}
                      </Button>
                    </div>
                    <div className="grid grid-cols-3 gap-2">
                      {eachMonthOfInterval({
                        start: startOfYear(new Date(selectedYear, 0)),
                        end: endOfYear(new Date(selectedYear, 0)),
                      }).map((month) => {
                        const isCurrent =
                          month.getMonth() === currentMonth && selectedYear === currentYear;

                        const isDisabled =
                          isBefore(month, startOfYear(startDate)) ||
                          isAfter(month, endOfYear(endDate));

                        return (
                          <Button
                            key={month.getTime()}
                            variant={isCurrent ? "default" : "outline"}
                            size="sm"
                            className="text-xs font-semibold"
                            data-active={isCurrent}
                            disabled={isDisabled}
                            onClick={() => onMonthSelect(month)}
                          >
                            {format(month, "MMM")}
                          </Button>
                        );
                      })}
                    </div>
                  </div>
                )}
              </div>
            </ScrollArea>
          </div>
        </div>
      )}
    </div>
  );
}

function CaptionLabel({
  displayMonth,
  isYearView,
  setIsYearView,
}: {
  displayMonth: Date;
  isYearView: boolean;
  setIsYearView: React.Dispatch<React.SetStateAction<boolean>>;
}) {
  return (
    <Button
      className="data-[state=open]:text-muted-foreground flex items-center text-xs font-bold tracking-wider uppercase transition-all hover:bg-transparent [&[data-state=open]>svg]:rotate-180"
      data-state={isYearView ? "open" : "closed"}
      onClick={() => setIsYearView((prev) => !prev)}
      size="sm"
      variant="ghost"
    >
      {format(displayMonth, "MMMM yyyy")}
      <ChevronDown className="text-muted-foreground size-4 shrink-0 transition-transform duration-200" />
    </Button>
  );
}
