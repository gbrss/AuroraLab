// Lectura del español: dónde se corta cada palabra y cómo suena cada letra.
// Copyright (C) 2026 Kadmiel Software. Licencia GPL-3.0-or-later.
#include "Habla.h"

#include <algorithm>

namespace auroralab {

namespace {
// Una letra ya en minúscula, con sus marcas aparte.
struct Letra { char32_t c = 0; bool tilde = false, dieresis = false, corta = false, une = false; size_t en = 0, largo = 0; };

std::vector<Letra> letras(const std::string& s) {
    std::vector<Letra> r;
    for (size_t i = 0; i < s.size();) {
        const auto b = uint8_t(s[i]); size_t n = b < 0x80 ? 1 : b >= 0xF0 ? 4 : b >= 0xE0 ? 3 : 2; n = std::min(n, s.size() - i);
        char32_t c = n == 1 ? b : b & (0x7F >> n); for (size_t k = 1; k < n; ++k) c = (c << 6) | (uint8_t(s[i + k]) & 0x3F);
        Letra l; l.en = i; l.largo = n;
        if (c >= 'A' && c <= 'Z') c += 32; else if (c >= 0xC0 && c <= 0xDE && c != 0xD7) c += 32;
        switch (c) {
            case U'á': case U'à': case U'â': case U'ã': l.tilde = true; c = 'a'; break;
            case U'é': case U'è': case U'ê': l.tilde = true; c = 'e'; break;
            case U'í': case U'ì': l.tilde = true; c = 'i'; break;
            case U'ó': case U'ò': case U'ô': case U'õ': l.tilde = true; c = 'o'; break;
            case U'ú': case U'ù': l.tilde = true; c = 'u'; break;
            case U'ü': l.dieresis = true; c = 'u'; break;
            case U'ç': c = 's'; break;
            default: break;
        }
        // Una tilde suelta detrás de la letra (así la escriben algunos teléfonos).
        if (c == 0x301 && !r.empty()) { r.back().tilde = true; r.back().largo += n; i += n; continue; }
        if (c == 0x303 && !r.empty() && r.back().c == 'n') { r.back().c = U'ñ'; r.back().largo += n; i += n; continue; }
        if (c == 0x308 && !r.empty()) { r.back().dieresis = true; r.back().largo += n; i += n; continue; }
        l.c = c; r.push_back(l); i += n;
    }
    return r;
}
bool vocal(char32_t c) { return c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u'; }
bool letra(char32_t c) { return (c >= 'a' && c <= 'z') || c == U'ñ'; }

// Un trozo de palabra visto como sonido: qué consonante o vocal es y qué letras ocupa.
struct Pieza { Fono f = Fono::Nada; int a = 0; bool vocal = false, fuerte = false, tilde = false, corta = false, une = false; };

// Palabras en que la x suena como j, por costumbre.
bool xComoJ(const std::vector<Letra>& p) {
    for (const char* q : {"mexic", "mejic", "oaxac", "texa", "ximena", "xavier"}) { size_t i = 0; while (q[i] && i < p.size() && p[i].c == char32_t(q[i])) ++i; if (!q[i]) return true; }
    return false;
}

// Las letras de una palabra, convertidas en sonidos. Lo que suena distinto según la posición
// (la b suave, por ejemplo) se decide después, cuando ya se sabe qué hay alrededor.
std::vector<Pieza> sonidos(const std::vector<Letra>& p) {
    std::vector<Pieza> r; const int n = int(p.size()); const bool xj = xComoJ(p);
    const auto en = [&](int i) { return i >= 0 && i < n ? p[size_t(i)].c : char32_t(0); };
    // Dos letras que suenan como una no se juntan si quien escribe las separó.
    const auto junto = [&](int i) { return i < n && !p[size_t(i)].corta && !p[size_t(i)].une ? p[size_t(i)].c : char32_t(0); };
    const auto pone = [&](Fono f, int a) { Pieza q; q.f = f; q.a = a; r.push_back(q); };
    const auto pon = [&](Fono f, int i) { Pieza q; q.f = f; q.a = i; q.vocal = true; q.tilde = p[size_t(i)].tilde; q.fuerte = f == Fono::A || f == Fono::E || f == Fono::O || q.tilde; r.push_back(q); };
    for (int i = 0; i < n; ++i) {
        const char32_t c = en(i), s = junto(i + 1), t = s ? junto(i + 2) : char32_t(0);
        const bool inicio = i == 0 || p[size_t(i)].une;
        switch (c) {
            case 'a': pon(Fono::A, i); break;
            case 'e': pon(Fono::E, i); break;
            case 'i': pon(Fono::I, i); break;
            case 'o': pon(Fono::O, i); break;
            case 'u': pon(Fono::U, i); break;
            case 'y': if (vocal(s)) pone(Fono::Ye, i); else pon(Fono::I, i); break;
            case 'b': case 'v': pone(Fono::B, i); break;
            case 'c':
                if (s == 'h') { pone(Fono::Ch, i); ++i; }
                else pone(s == 'e' || s == 'i' ? Fono::S : Fono::K, i);
                break;
            case 'd': pone(Fono::D, i); break;
            case 'f': pone(Fono::F, i); break;
            case 'g':
                if (s == 'e' || s == 'i') pone(Fono::J, i);
                else if (s == 'u' && (t == 'e' || t == 'i') && !p[size_t(i + 1)].dieresis) { pone(Fono::G, i); ++i; }
                else pone(Fono::G, i);
                break;
            case 'h':
                // "hue" y "hie" parten con un sonido propio.
                if (s == 'u' && vocal(t)) pone(Fono::G, i);
                else if (s == 'i' && t == 'e') { pone(Fono::Ye, i); ++i; }
                break;
            case 'j': pone(Fono::J, i); break;
            case 'k': pone(Fono::K, i); break;
            case 'l': if (s == 'l') { pone(Fono::Ye, i); ++i; } else pone(Fono::L, i); break;
            case 'm': pone(Fono::M, i); break;
            case 'n': pone(Fono::N, i); break;
            case U'ñ': pone(Fono::Nh, i); break;
            case 'p': if (s == 'h') { pone(Fono::F, i); ++i; } else if (!inicio || (s != 's' && s != 't')) pone(Fono::P, i); break;
            case 'q': pone(Fono::K, i); if (s == 'u') ++i; break;
            case 'r': {
                const char32_t antes = en(i - 1);
                if (s == 'r') { pone(Fono::Rr, i); ++i; }
                else pone(inicio || antes == 'n' || antes == 'l' || antes == 's' ? Fono::Rr : Fono::R, i);
                break;
            }
            case 's': pone(s == 'h' ? Fono::Ch : Fono::S, i); if (s == 'h') ++i; break;
            case 't': pone(Fono::T, i); break;
            case 'w': pone(Fono::G, i); pone(Fono::W, i); break;
            case 'x': if (xj) { pone(Fono::J, i); break; } if (!inicio) pone(Fono::K, i); pone(Fono::S, i); break;
            case 'z': pone(Fono::S, i); break;
            default: break;
        }
    }
    // Una h entre letras no suena, pero se muestra: se la lleva el sonido que sigue.
    for (auto& q : r) {
        while (q.a > 0 && p[size_t(q.a - 1)].c == 'h' && !p[size_t(q.a)].corta && std::none_of(r.begin(), r.end(), [&](const Pieza& o) { return o.a == q.a - 1; }) && (q.a < 2 || (p[size_t(q.a - 2)].c != 'c' && p[size_t(q.a - 2)].c != 's' && p[size_t(q.a - 2)].c != 'p'))) --q.a;
        q.corta = p[size_t(q.a)].corta; q.une = p[size_t(q.a)].une;
    }
    return r;
}

bool juntas(Fono a, Fono b) {  // las que parten juntas una sílaba: "bra", "pla", "tro"
    const bool l = b == Fono::L, r = b == Fono::R;
    if (!l && !r) return false;
    if (a == Fono::P || a == Fono::B || a == Fono::F || a == Fono::K || a == Fono::G) return true;
    return (a == Fono::T || a == Fono::D) && r;
}
// Dos vocales seguidas van en la misma sílaba si una es débil (i, u) y no lleva tilde.
bool pegadas(const Pieza& a, const Pieza& b) {
    if (b.corta) return false;
    if (b.une) return true;
    if (a.f == b.f) return false;
    const bool da = a.f == Fono::I || a.f == Fono::U, db = b.f == Fono::I || b.f == Fono::U;
    return (da && !a.tilde) || (db && !b.tilde);
}

void palabra(const std::string& texto, const std::vector<Letra>& p, std::vector<Silaba>& sale) {
    const auto s = sonidos(p); if (s.empty()) return;
    const int n = int(s.size());
    // Grupos de vocales: cada uno es una sílaba.
    std::vector<std::pair<int, int>> v;
    for (int i = 0; i < n; ++i) {
        if (!s[size_t(i)].vocal) continue;
        int j = i + 1; while (j < n && j - i < 4 && s[size_t(j)].vocal && pegadas(s[size_t(j - 1)], s[size_t(j)])) ++j;
        v.push_back({i, j}); i = j - 1;
    }
    const size_t primera = sale.size();
    // Cada letra se muestra en una sola sílaba: van desde donde parte una hasta donde parte la otra.
    const auto trozo = [&](int a, int b) {
        const size_t x = p[a ? size_t(s[size_t(a)].a) : 0].en, y = b < n ? p[size_t(s[size_t(b)].a)].en : p.back().en + p.back().largo;
        std::string t = texto.substr(x, y - x); while (!t.empty() && (t.back() == '-' || t.back() == '_' || t.back() == '~')) t.pop_back();
        return t;
    };
    if (v.empty()) {  // solo consonantes: "mmm", "sh"
        Silaba q; q.texto = trozo(0, n); for (const auto& x : s) q.antes.push_back(x.f); sale.push_back(q);
    }
    int desde = 0;
    for (size_t k = 0; k < v.size(); ++k) {
        int hasta = n;
        if (k + 1 < v.size()) {
            // Las consonantes que quedan entre dos vocales se reparten, salvo que venga decidido.
            const int a = v[k].second, b = v[k + 1].first, c = b - a; int corte = -1;
            for (int i = a; i <= b; ++i) if (s[size_t(i)].corta) corte = i;
            if (corte >= 0) hasta = corte;
            else if (c <= 1) hasta = a;
            else hasta = b - (juntas(s[size_t(b - 2)].f, s[size_t(b - 1)].f) || s[size_t(b - 1)].f == Fono::W ? 2 : 1);
        }
        Silaba q; q.texto = trozo(desde, hasta);
        for (int i = desde; i < v[k].first; ++i) q.antes.push_back(s[size_t(i)].f);
        // Se sostiene la vocal abierta; si las dos son débiles, la segunda.
        int f = -1; for (int i = v[k].first; i < v[k].second; ++i) if (s[size_t(i)].fuerte && (f < 0 || s[size_t(i)].tilde || s[size_t(i)].une)) f = i;
        if (f < 0) f = v[k].second - 1;
        for (int i = v[k].first; i < v[k].second; ++i) {
            const Fono x = s[size_t(i)].f; const bool debil = x == Fono::I || x == Fono::U;
            q.nucleo.push_back(i != f && debil ? (x == Fono::I ? Fono::Y : Fono::W) : x); q.acento |= s[size_t(i)].tilde;
        }
        q.fuerte = f - v[k].first;
        for (int i = v[k].second; i < hasta; ++i) q.despues.push_back(s[size_t(i)].f);
        sale.push_back(q); desde = hasta;
        // Un guion bajo dentro de la palabra alarga la vocal una nota más.
        if (hasta < n) for (size_t i = p[size_t(s[size_t(hasta)].a)].en; i-- > 0 && (texto[i] == '_' || texto[i] == '~');) { Silaba x; x.texto = "_"; x.sigue = true; sale.push_back(x); }
    }
    sale.back().fin = true;
    // El acento, si no viene escrito: la penúltima, o la última si termina en consonante que no sea n ni s.
    std::vector<size_t> van; bool ya = false; for (size_t i = primera; i < sale.size(); ++i) if (!sale[i].sigue) { van.push_back(i); ya |= sale[i].acento; }
    if (!ya) { const char32_t u = p.back().c; const bool llana = vocal(u) || u == 'n' || u == 's'; sale[van[van.size() - (llana && van.size() > 1 ? 2 : 1)]].acento = true; }
}
}  // namespace

std::vector<Silaba> leerLetra(const std::string& texto) {
    std::vector<Silaba> r; const auto l = letras(texto);
    const auto sigue = [&](size_t i) { return i < l.size() && letra(l[i].c); };
    bool parte = true; size_t van = 0;
    const auto marca = [&] { if (r.size() > van) { if (parte) { r[van].linea = true; parte = false; } van = r.size(); } };
    for (size_t i = 0; i < l.size();) {
        marca(); if (l[i].c == '\n') parte = true;
        if (l[i].c == '_' || l[i].c == '~') { Silaba q; q.texto = "_"; q.sigue = true; r.push_back(q); ++i; continue; }
        if (!letra(l[i].c)) { ++i; continue; }
        // Una palabra llega hasta algo que no sea letra. Un guion marca un corte, y un apóstrofo une
        // dos palabras en la misma sílaba: "te'amo".
        std::vector<Letra> p; bool corta = false, une = false; size_t j = i;
        for (; j < l.size(); ++j) {
            const char32_t c = l[j].c;
            if (letra(c)) { p.push_back(l[j]); p.back().corta = corta; p.back().une = une; corta = une = false; continue; }
            size_t k = j; while (k < l.size() && (l[k].c == '_' || l[k].c == '~')) ++k;
            if (k > j && sigue(k)) { corta = true; j = k - 1; }
            else if (c == '-' && sigue(j + 1)) corta = true;
            else if ((c == '\'' || c == U'’') && sigue(j + 1)) une = true;
            else break;
        }
        palabra(texto, p, r);
        i = j;
    }
    marca();
    // Entre vocales, b, d y g se suavizan; después de una pausa o de una nasal son firmes. Cuenta
    // también lo que quedó al final de la sílaba anterior, aunque sea de otra palabra.
    Fono antes = Fono::Nada;
    const auto nasal = [](Fono f) { return f == Fono::M || f == Fono::N || f == Fono::Nh || f == Fono::Ng; };
    for (auto& q : r) {
        if (q.sigue) continue;
        const auto pasa = [&](Fono& f) {
            if (f == Fono::B && antes != Fono::Nada && !nasal(antes)) f = Fono::Be;
            if (f == Fono::D && antes != Fono::Nada && !nasal(antes) && antes != Fono::L) f = Fono::De;
            if (f == Fono::G && antes != Fono::Nada && !nasal(antes)) f = Fono::Ge;
            antes = f;
        };
        for (auto& f : q.antes) pasa(f);
        for (auto& f : q.nucleo) pasa(f);
        for (auto& f : q.despues) pasa(f);
    }
    // La n toma el lugar de lo que sigue: "un beso" suena "um beso", "tango" lleva una n de atrás.
    Fono luego = Fono::Nada;
    for (size_t i = r.size(); i-- > 0;) {
        auto& q = r[i]; if (q.sigue) continue;
        if (!q.despues.empty() && q.despues.back() == Fono::N) {
            Fono& f = q.despues.back();
            if (luego == Fono::P || luego == Fono::B || luego == Fono::M) f = Fono::M;
            else if (luego == Fono::K || luego == Fono::G || luego == Fono::J) f = Fono::Ng;
            else if (luego == Fono::Ch || luego == Fono::Ye) f = Fono::Nh;
        }
        luego = !q.antes.empty() ? q.antes[0] : !q.nucleo.empty() ? q.nucleo[0] : Fono::Nada;
    }
    return r;
}

std::string silabasDe(const std::string& letra) { std::string r; for (const auto& q : leerLetra(letra)) { if (!r.empty()) r += '\n'; r += q.texto; } return r; }

}  // namespace auroralab
