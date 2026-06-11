package com.grinmain.proxy.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import com.grinmain.proxy.R;
import com.grinmain.proxy.models.ProxyModel;
import java.util.List;

public class ProxyAdapter extends RecyclerView.Adapter<ProxyAdapter.ViewHolder> {
    private List<ProxyModel> proxies;
    private Context context;
    private int selectedPosition = -1;

    public interface OnProxyAction {
        void onPing(int position);
        void onSelect(int position);
    }

    private OnProxyAction listener;

    public ProxyAdapter(Context ctx, List<ProxyModel> proxies, OnProxyAction listener) {
        this.context = ctx;
        this.proxies = proxies;
        this.listener = listener;
    }

    public void setProxies(List<ProxyModel> list) {
        this.proxies = list;
        notifyDataSetChanged();
    }

    public void setSelectedPosition(int pos) {
        int old = selectedPosition;
        selectedPosition = pos;
        if (old >= 0) notifyItemChanged(old);
        if (pos >= 0) notifyItemChanged(pos);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(context).inflate(R.layout.item_proxy, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        ProxyModel p = proxies.get(position);
        h.tvNumber.setText("Прокси #" + (position + 1));
        h.tvPing.setText(p.getPingDisplay());

        // Status dot
        boolean hasPing = p.getPingMs() >= 0;
        h.statusDot.setBackgroundResource(hasPing ? R.drawable.dot_online : R.drawable.dot_offline);

        // Selected state
        boolean isSelected = (position == selectedPosition);
        h.btnSelect.setBackgroundResource(isSelected ? R.drawable.btn_selected : R.drawable.btn_select);
        h.btnSelect.setText(isSelected ? "АКТИВЕН" : "ВЫБРАТЬ");
        h.btnSelect.setTextColor(context.getResources().getColor(
            isSelected ? R.color.colorPrimary : R.color.colorGreen));

        // Card highlight
        h.card.setCardBackgroundColor(context.getResources().getColor(
            isSelected ? R.color.colorCard : R.color.colorCardDark));

        h.btnPing.setOnClickListener(v -> {
            if (listener != null) listener.onPing(h.getAdapterPosition());
        });
        h.btnSelect.setOnClickListener(v -> {
            if (listener != null) listener.onSelect(h.getAdapterPosition());
        });
    }

    @Override
    public int getItemCount() { return proxies != null ? proxies.size() : 0; }

    static class ViewHolder extends RecyclerView.ViewHolder {
        CardView card;
        View statusDot;
        TextView tvNumber, tvPing;
        Button btnPing, btnSelect;

        ViewHolder(View v) {
            super(v);
            card = (CardView) v;
            statusDot = v.findViewById(R.id.statusDot);
            tvNumber = v.findViewById(R.id.tvProxyNumber);
            tvPing = v.findViewById(R.id.tvProxyPing);
            btnPing = v.findViewById(R.id.btnPing);
            btnSelect = v.findViewById(R.id.btnSelect);
        }
    }
}
