package com.bpdiary.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class ReadingAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnReadingClick {
        void onClick(Reading reading);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_ITEM = 1;

    private static final class Row {
        final Reading reading;
        final LocalDate day;
        final String average;

        Row(Reading reading, LocalDate day, String average) {
            this.reading = reading;
            this.day = day;
            this.average = average;
        }

        boolean isHeader() {
            return reading == null;
        }
    }

    private final boolean grouped;
    private final OnReadingClick listener;
    private final List<Row> rows = new ArrayList<>();

    public ReadingAdapter(boolean grouped, OnReadingClick listener) {
        this.grouped = grouped;
        this.listener = listener;
    }

    public void submit(List<Reading> readings) {
        rows.clear();
        if (readings == null || readings.isEmpty()) {
            notifyDataSetChanged();
            return;
        }

        if (!grouped) {
            for (Reading reading : readings) {
                rows.add(new Row(reading, null, null));
            }
        } else {
            int index = 0;
            while (index < readings.size()) {
                LocalDate day = Formats.toLocal(readings.get(index).measuredAt).toLocalDate();
                int end = index;
                List<Reading> dayReadings = new ArrayList<>();
                while (end < readings.size()
                        && Formats.toLocal(readings.get(end).measuredAt).toLocalDate().equals(day)) {
                    dayReadings.add(readings.get(end));
                    end++;
                }
                ReadingRepository.Summary summary = ReadingRepository.Summary.from(dayReadings);
                String average = "平均 " + UiUtils.bp(summary.avgSystolic, summary.avgDiastolic);
                rows.add(new Row(null, day, average));
                for (Reading reading : dayReadings) {
                    rows.add(new Row(reading, day, null));
                }
                index = end;
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).isHeader() ? TYPE_HEADER : TYPE_ITEM;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(inflater.inflate(R.layout.item_day_header, parent, false));
        }
        return new ReadingHolder(inflater.inflate(R.layout.item_reading, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (holder instanceof HeaderHolder) {
            HeaderHolder h = (HeaderHolder) holder;
            long dayMillis = row.day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            h.date.setText(Formats.dayHeader(h.itemView.getContext(), dayMillis));
            h.average.setText(row.average);
        } else {
            ReadingHolder h = (ReadingHolder) holder;
            Reading reading = row.reading;
            h.when.setText(Formats.relativeDateTime(h.itemView.getContext(), reading.measuredAt));
            h.sys.setText(String.valueOf(reading.systolic));
            h.dia.setText(String.valueOf(reading.diastolic));
            h.pulse.setText(String.valueOf(reading.pulse));
            UiUtils.styleCategoryChip(h.category,
                    reading.category(AppPreferences.getStandard(h.itemView.getContext())), false);
            if (reading.note.isEmpty()) {
                h.note.setVisibility(View.GONE);
            } else {
                h.note.setText(reading.note);
                h.note.setVisibility(View.VISIBLE);
            }
            h.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onClick(reading);
            });
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    private static final class HeaderHolder extends RecyclerView.ViewHolder {
        final TextView date;
        final TextView average;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            date = itemView.findViewById(R.id.headerDate);
            average = itemView.findViewById(R.id.headerAverage);
        }
    }

    private static final class ReadingHolder extends RecyclerView.ViewHolder {
        final TextView when;
        final TextView sys;
        final TextView dia;
        final TextView pulse;
        final TextView category;
        final TextView note;

        ReadingHolder(@NonNull View itemView) {
            super(itemView);
            when = itemView.findViewById(R.id.itemWhen);
            sys = itemView.findViewById(R.id.itemSys);
            dia = itemView.findViewById(R.id.itemDia);
            pulse = itemView.findViewById(R.id.itemPulse);
            category = itemView.findViewById(R.id.itemCategory);
            note = itemView.findViewById(R.id.itemNote);
        }
    }
}
