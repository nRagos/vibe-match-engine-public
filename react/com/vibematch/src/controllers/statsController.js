import axios from "axios";
import { DashboardStatsDTO } from "../dto/DashboardStatsDTO";

const API_BASE = import.meta.env.VITE_API_BASE;

// GET /api/v1/stats/dashboard — called by HomePage on mount for the stat tiles
export async function fetchDashboardStats() {
    const response = await axios.get(`${API_BASE}/stats/dashboard`);
    return DashboardStatsDTO.from(response.data);
}
