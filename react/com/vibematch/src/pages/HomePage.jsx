import App from "../App";
import { Link } from 'react-router-dom';
import Login from "./LoginForm";
import { CampaignCard, GeneralCard } from "../components/screen elements/Card";

export default function HomePage() {
    return (
        <div>
            <h1>Home Page</h1>

            <div
                style={{
                    display: "grid",
                    gridTemplateColumns: "repeat(2, minmax(200px, 2fr))",
                    gap: "1rem",
                    alignItems: "start",
                    marginTop: "2rem",
                }}
            >
                <Link to="/newcampaign">
                   {/* <button>New Campaign</button> */}
                    <GeneralCard title="New Campaign" content="lets create a new campaign" backgroundColor="var(--card-coral)" />
                </Link>
            <Link to="/viewcampaigns">
               {/* <button>View Campaigns</button> */}
                <GeneralCard title="View Campaigns" content="lets view some campaigns" backgroundColor="var(--card-amber)" />

            </Link>
            <Link to="/customlist">
                {/* <button>Custom Creator List</button> */}
                <GeneralCard title="Custom Creator List " content="**COMING SOON** lets view some custom creator lists" backgroundColor="var(--card-teal)" />
            </Link>
            <Link to="/contentupload">
                {/* <button>Content Upload</button> */}
                <GeneralCard title="Content Upload" content="lets upload some content" backgroundColor="var(--card-sage)" />
            </Link>
            </div>
        </div>
    );
}